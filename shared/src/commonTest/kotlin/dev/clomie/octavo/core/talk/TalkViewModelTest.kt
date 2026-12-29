package dev.clomie.octavo.core.talk

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TalkViewModelTest : ViewModelTest() {
    private var error: String? = null
    private var markdown = "- [ ] a"
    private var isOffline = false
    private val sent = mutableListOf<String>()
    private val replies = mutableListOf("質問")
    private var head = "head-1"

    /** 会話の ID と、最新の差分での行番号 */
    private val lines = mutableMapOf<String, Int?>("thread" to 2)

    @Test
    fun keepsTalksWhenReloadingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.talks != null && it.progress == Progress() }
            assertEquals(2, loaded.talks?.size)
            // PR 全体へのコメントは、解決するものではない
            assertEquals(listOf("thread"), loaded.unresolved?.map { it.id })

            error = "rate limited"
            viewModel.refresh(byUser = false)

            val failed = viewModel.state.first { it.progress.error != null }
            assertEquals("rate limited", failed.progress.error)
            assertEquals(loaded.talks, failed.talks)
        }

    /** push で行番号が変わっても、前の差分では元の行に残し、行の分からない会話はファイルだけを指す */
    @Test
    fun keepsLinesOfOlderDiff() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            head = "head-2"
            lines += mapOf("thread" to 9, "new" to 5)
            replies += "Reply"
            viewModel.refresh(byUser = false)
            val moved = viewModel.state.first { it.headCommit == "head-2" && it.progress == Progress() }

            fun linesAt(commit: String) =
                moved
                    .talksAt(commit)
                    .orEmpty()
                    .mapNotNull { talk -> talk.place?.let { talk.id to it.position.line } }
                    .toMap()
            assertEquals(mapOf("thread" to 9, "new" to 5), linesAt("head-2"))
            assertEquals(mapOf("thread" to 2, "new" to null), linesAt("head-1"))
            // 会話の内容は、前の差分でも新しいものを見せる
            assertEquals(listOf(2, 2, 1), moved.talksAt("head-1")?.map { it.posts.size }?.sortedDescending())
        }

    /** 画面が描き直す前に続けて押しても、どちらも残す */
    @Test
    fun togglesTasksInOrder() =
        runTest {
            markdown = "- [ ] a\n- [ ] b"
            val viewModel = viewModel()
            val post = viewModel.loadedPost()

            viewModel.perform(TalkAction.ToggleTask(post, index = 0))
            viewModel.perform(TalkAction.ToggleTask(post, index = 1))
            val _ = viewModel.state.first { it.progress == Progress() }

            assertContains(sent.last(), "updateIssueComment")
            assertEquals("- [x] a\n- [x] b", markdown)
            assertEquals(listOf(true, true), viewModel.shownTasks())
        }

    /** 応答がすぐに返り、変えている途中の状態を画面が受け取らなくても、変え終えたことが残る */
    @Test
    fun countsFinishedChanges() =
        runTest {
            markdown = "- [ ] a\n- [ ] b"
            val viewModel = viewModel()
            val post = viewModel.loadedPost()
            assertEquals(0, viewModel.state.value.changeCount)

            viewModel.perform(TalkAction.ToggleTask(post, index = 0))
            val _ = viewModel.state.first { it.changeCount == 1 && it.progress == Progress() }
            isOffline = true
            viewModel.perform(TalkAction.ToggleTask(post, index = 1))

            // 途中で通信が切れると、GitHub が変えたかどうかが分からないため、失敗も数える
            val _ = viewModel.state.first { it.changeCount == 2 && it.progress.error != null }
        }

    /** 送れず、読み直しもできないときも、変えられなかった項目だけを元に戻す */
    @Test
    fun revertsTasksWhenOffline() =
        runTest {
            markdown = "- [ ] a\n- [x] b"
            val viewModel = viewModel()
            val post = viewModel.loadedPost()
            isOffline = true

            viewModel.perform(TalkAction.ToggleTask(post, index = 0))
            viewModel.perform(TalkAction.ToggleTask(post, index = 1))
            assertEquals(listOf(true, false), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(false, true), viewModel.shownTasks())
        }

    /** 同じ項目を続けて押し、どちらも送れなかったときも、元に戻す */
    @Test
    fun revertsRepeatedTaskWhenOffline() =
        runTest {
            markdown = "- [ ] a"
            val viewModel = viewModel()
            val post = viewModel.loadedPost()
            isOffline = true

            viewModel.perform(TalkAction.ToggleTask(post, index = 0))
            viewModel.perform(TalkAction.ToggleTask(post, index = 0))
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(false), viewModel.shownTasks())
        }

    /** 続けて付け外ししても、押した順に送る */
    @Test
    fun setsReactionsInOrder() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(TalkAction.SetReaction("a", ReactionKind.Heart, isOn = true))
            assertEquals(listOf(Reaction(ReactionKind.Heart, 1, isMine = true)), viewModel.shownReactions())
            viewModel.perform(TalkAction.SetReaction("a", ReactionKind.Heart, isOn = false))
            val _ = viewModel.state.first { it.progress == Progress() }

            assertEquals(listOf("addReaction", "removeReaction"), sent.map { Mutation.find(it)!!.value })
            sent.forEach { assertContains(it, """"subjectId":"a","content":"HEART"""") }
            assertEquals(emptyList(), viewModel.shownReactions())
        }

    /** 送れず、読み直しもできないときも、付けたように見せない */
    @Test
    fun revertsReactionWhenOffline() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()
            isOffline = true

            viewModel.perform(TalkAction.SetReaction("a", ReactionKind.Heart, isOn = true))
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(emptyList(), viewModel.shownReactions())
        }

    @Test
    fun sendsAndShowsReply() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(TalkAction.Send(THREAD, "  直しました\n"))
            val done = viewModel.state.first { it.progress == Progress() }

            // 前後の空白は送らない
            assertContains(sent.single(), """"body":"直しました"""")
            assertEquals(THREAD, done.sentTo)
            assertEquals(
                2,
                done.talks
                    ?.find { it.id == "thread" }
                    ?.posts
                    ?.size,
            )
            viewModel.perform(TalkAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    /** 送れなければ、書いた文を残せるように、送り終えたことにしない */
    @Test
    fun keepsDraftWhenSendingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()
            isOffline = true

            viewModel.perform(TalkAction.Send(THREAD, "直しました"))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertNull(failed.sentTo)
        }

    /** 送った後の読み直しだけが失敗しても、同じ文をもう一度送らせない */
    @Test
    fun clearsDraftEvenIfReloadingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()
            error = "rate limited"

            viewModel.perform(TalkAction.Send(THREAD, "直しました"))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(1, sent.size)
            assertEquals(THREAD, failed.sentTo)
        }

    @Test
    fun resolvesAtOnceAndRevertsWhenOffline() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(TalkAction.SetResolved("thread", isResolved = true))
            assertEquals(emptyList(), viewModel.state.value.unresolved)
            val _ = viewModel.state.first { it.progress == Progress() }
            assertContains(sent.single(), "resolveReviewThread")

            isOffline = true
            viewModel.perform(TalkAction.SetResolved("thread", isResolved = false))
            assertEquals(
                1,
                viewModel.state.value.unresolved
                    ?.size,
            )
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(emptyList(), failed.unresolved)
        }

    /** 消すとすぐに見えなくなり、文が残らない会話も無くなる。消せなければ、元の所に戻す */
    @Test
    fun deletesAtOnceAndRevertsWhenOffline() =
        runTest {
            replies += "返事"
            val viewModel = viewModel()
            viewModel.load()

            viewModel.delete("a")
            assertEquals(mapOf("thread" to 2), viewModel.shownPosts())
            viewModel.delete("post-0")
            assertEquals(mapOf("thread" to 1), viewModel.shownPosts())
            val _ = viewModel.state.first { it.progress == Progress() }
            assertContains(sent[0], "deleteIssueComment")
            assertContains(sent[0], """"input":{"id":"a"}""")
            assertContains(sent[1], "deletePullRequestReviewComment")
            assertContains(sent[1], """"input":{"id":"post-0"}""")

            isOffline = true
            viewModel.delete("post-1")
            assertEquals(emptyMap(), viewModel.shownPosts())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(mapOf("thread" to 1), viewModel.shownPosts())
        }

    @Test
    fun findsPeopleToMention() =
        runTest {
            val viewModel = viewModel()

            viewModel.perform(TalkAction.FindPeople("r"))

            val found = viewModel.state.first { it.people.size == 2 }
            assertEquals(listOf("hana-k", "ritsu"), found.people.map { it.login })
        }

    private fun TalkViewModel.delete(id: String) {
        val post =
            state.value.talks!!
                .flatMap { it.posts }
                .single { it.id == id }
        perform(TalkAction.Delete(post.deletable!!))
    }

    /** 会話ごとの、文の数 */
    private fun TalkViewModel.shownPosts() =
        state.value.talks!!
            .associate { it.id to it.posts.size }

    @IgnorableReturnValue
    private suspend fun TalkViewModel.load(): TalkUiState {
        refresh(byUser = false)
        return state.first { it.talks != null && it.progress == Progress() }
    }

    private suspend fun TalkViewModel.loadedPost(): Post =
        load()
            .talks!!
            .single { it.id == "a" }
            .posts
            .single()

    private fun TalkViewModel.shownTasks() =
        state.value.talks
            ?.single { it.id == "a" }
            ?.posts
            ?.single()
            ?.body
            ?.tasks()
            ?.map { it.isDone }

    private fun TalkViewModel.shownReactions() =
        state.value.talks
            ?.single { it.id == "a" }
            ?.posts
            ?.single()
            ?.reactions
            ?.items

    /** 提案を取り込んだら、会話を解決済みにして読み直す。断られたら、解決済みにしない */
    @Test
    fun resolvesAppliedSuggestion() =
        runTest {
            replies += "提案"
            lines["thread"] = 2
            val viewModel = viewModel()
            val talk =
                viewModel
                    .load()
                    .talks!!
                    .single { it.id == "thread" }

            viewModel
                .perform(TalkAction.ApplySuggestion(talk, talk.posts.first(), MarkdownBlock.Suggestion("old", "別の提案")))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals("Outdated suggestions cannot be applied", failed.progress.error)
            assertEquals(emptyList(), sent)

            viewModel
                .perform(TalkAction.ApplySuggestion(talk, talk.posts.first(), MarkdownBlock.Suggestion("old", "new")))
            val _ = viewModel.state.first { it.changeCount == 2 }
            assertEquals(listOf(true, false), sent.map { "createCommitOnBranch" in it })
            assertContains(sent.last(), "resolveReviewThread")
        }

    /** 書き換えた文を保存すると、画面を読み直し、入力欄を閉じる */
    @Test
    fun savesEditedText() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()
            val body = EditableBody(EditableBody.Kind.Comment, "a")

            viewModel.perform(TalkAction.Edit(SourceAction.Open(body)))
            val opened = viewModel.state.first { it.opened != null }.opened!!
            assertEquals(body, opened.body)
            val text = opened.text.copy(body = "- [x] 書き換えた項目")
            viewModel.perform(TalkAction.Edit(SourceAction.Save(body, opened.text, text)))
            val done = viewModel.state.first { it.sentTo != null && it.progress == Progress() }

            assertEquals(Recipient.Source(body), done.sentTo)
            assertNull(done.opened)
            assertEquals(listOf(true), viewModel.shownTasks())
            viewModel.perform(TalkAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    private suspend fun viewModel(): TalkViewModel {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                if ("mentionableUsers" in body) return@fakeGitHub MENTIONABLE
                if ("participants" in body) return@fakeGitHub RELATED
                answerSuggestion(body)?.let { return@fakeGitHub it }
                if ("mutation" in body) {
                    sent += body
                    val text = Body.find(body)?.groupValues?.get(1)
                    if ("updateIssueComment" in body) markdown = text!!.replace("\\n", "\n")
                    if ("Reply" in body) replies += text!!
                    return@fakeGitHub """{"data": {}}"""
                }
                if ("node(id" in body) return@fakeGitHub bodyResponse(markdown)
                val list =
                    when {
                        "list: comments" in body -> {
                            nodes(comment())
                        }

                        "list: reviewThreads" in body -> {
                            nodes(
                                *lines.map { (id, line) -> thread(id, line) }.toTypedArray(),
                            )
                        }

                        else -> {
                            nodes()
                        }
                    }
                error?.let { """{"errors": [{"message": "$it"}]}""" }
                    ?: """{"data": {"repository": {"pullRequest": {"headRefOid": "$head", "list": $list}}}}"""
            }
        return TalkViewModel(PullRequestRef("toga4", "octavo", 42), TalkApi(gitHub), PeopleApi(gitHub))
    }

    /** 提案の取り込みで読み書きするもの */
    private fun answerSuggestion(body: String): String? =
        when {
            "comment: node" in body -> SUGGESTION

            "latest: object" in body -> TIP

            // ファイルの中身は、GraphQL を使わずに読む
            body.isEmpty() -> "old\nold\n"

            "createCommitOnBranch" in body -> COMMITTED.also { sent += body }

            else -> null
        }

    private fun comment() =
        """{"id": "a", "createdAt": "2026-01-01T00:00:00Z", "bodyHTML": "${taskHtml(markdown).replace("\"", "\\\"")}",
            "isMinimized": false, "viewerCanUpdate": true, "viewerCanDelete": true, "viewerDidAuthor": true, "viewerCanReact": true}"""

    private fun thread(
        id: String,
        line: Int?,
    ): String {
        val posts =
            replies.mapIndexed { index, text ->
                """{"id": "post-$index", "createdAt": "2026-01-01T00:0$index:00Z", "bodyHTML": "$text",
                    "isMinimized": false, "viewerCanUpdate": false, "viewerCanDelete": true, "viewerDidAuthor": true, "viewerCanReact": true}"""
            }
        return """{"id": "$id", "isResolved": false, "path": "a.kt", "diffSide": "RIGHT", "line": $line,
            "viewerCanReply": true, "viewerCanResolve": true, "viewerCanUnresolve": false,
            "comments": ${nodes(*posts.toTypedArray())}}"""
    }

    private companion object {
        val THREAD = Recipient.Thread("thread")
        const val MENTIONABLE =
            """{"data": {"viewer": {"login": "me"},
                "repository": {"mentionableUsers": {"nodes": [{"login": "ritsu"}]}}}}"""
        const val RELATED =
            """{"data": {"viewer": {"login": "me"},
                "repository": {"item": {"__typename": "PullRequest",
                    "author": {"login": "hana-k"}, "participants": {"nodes": []}}}}}"""
        const val SUGGESTION =
            """{"data": {
              "thread": {"path": "a.kt", "startLine": 2, "line": 2, "isOutdated": false,
                "pullRequest": {"headRefOid": "head", "headRefName": "fix",
                  "headRepository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}}}},
              "comment": {"body": "```suggestion\nnew\n```", "viewerDidAuthor": true, "author": null}
            }}"""
        const val COMMITTED = """{"data": {"result": {"commit": {"oid": "c0ffee2"}}}}"""
        const val TIP =
            """{"data": {"repository": {"ref": {"target": {"oid": "head"}},
              "read": {"oid": "blob-1"}, "latest": {"oid": "blob-1"}}}}"""
        val Mutation = Regex("(add|remove)Reaction")
        val Body = Regex(""""body":"([^"]*)"""")
    }
}
