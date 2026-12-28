package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.attribute.AttributeAction
import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.relation.RelationApis
import dev.clomie.octavo.core.relation.relatedNode
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.TimelineApi
import dev.clomie.octavo.core.timeline.commentNode
import dev.clomie.octavo.core.timeline.issueTimelineResponse
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class IssueViewModelTest : ViewModelTest() {
    private var status = "In progress"
    private var body = "- [ ] a"
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())

    /** 古い順 */
    private val comments = mutableListOf("- [ ] b")
    private var pageSize = 30

    /** コメントと出来事の一覧を読んだ、要求の本文 */
    private val reads = mutableListOf<String>()

    /** コメントと出来事の一覧の応答を、完了するまで待たせる */
    private var gate: CompletableDeferred<Unit>? = null

    /** 本文の応答を、完了するまで待たせる */
    private var bodyGate: CompletableDeferred<Unit>? = null
    private var isOffline = false
    private var error: String? = null
    private var timelineError: String? = null
    private val sent = mutableListOf<String>()

    @Test
    fun setsStatus() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()

            // 今の状態を選んでも、送らない
            viewModel.perform(IssueAction.SetStatus(issue.status))
            viewModel.perform(IssueAction.SetStatus(issue.statusChoices.first { it.name == "Done" }))
            val done = viewModel.state.first { it.progress == Progress() && it.issue?.status?.name == "Done" }

            assertEquals(true, done.issue?.status?.isClosed)
            assertContains(sent.single(), "setIssueStatus")
        }

    /** 元の Issue を選ぶと、Duplicate にして閉じる。Duplicate にした後で選び直しても、送らない */
    @Test
    fun closesAsDuplicate() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()
            val duplicate = issue.statusChoices.single { it.isDuplicate }

            viewModel.perform(IssueAction.FindIssues(""))
            val original =
                viewModel.state
                    .first { !it.issueChoices.isSearching }
                    .issueChoices.items
                    .single()
            repeat(2) {
                viewModel.perform(IssueAction.SetStatus(duplicate, original))
                val _ =
                    viewModel.state.first { state -> state.progress == Progress() && state.issue?.status == duplicate }
            }

            assertContains(sent.single(), """"statusId":"Duplicate","duplicateIssueId":"original"""")
        }

    /** 消した Issue を読み直すと失敗するため、読み直さずに前の画面へ戻る */
    @Test
    fun leavesAfterDeleting() =
        runTest {
            val viewModel = viewModel()
            val _ = viewModel.load()
            val readsBefore = reads.size

            viewModel.perform(IssueAction.Delete)
            val left = viewModel.state.first { it.departure != null && it.progress == Progress() }

            assertEquals(Departure(destination = null), left.departure)
            assertContains(sent.single(), "deleteIssue(input")
            assertEquals(readsBefore, reads.size)
        }

    /** 送れなければ、画面を閉じずに失敗を見せる */
    @Test
    fun staysWhenDeletingFails() =
        runTest {
            val viewModel = viewModel()
            val _ = viewModel.load()
            isOffline = true

            viewModel.perform(IssueAction.Delete)
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(null, failed.departure)
        }

    @Test
    fun keepsStatusWhenOffline() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()
            isOffline = true

            viewModel.perform(IssueAction.SetStatus(issue.statusChoices.first { it.name == "Done" }))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals("In progress", failed.issue?.status?.name)
        }

    /** 本文とコメントのチェックボックスを、それぞれの編集で送る */
    @Test
    fun togglesTasks() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()

            viewModel.perform(IssueAction.ToggleTask(issue.body, index = 0))
            viewModel.perform(IssueAction.ToggleTask(viewModel.shownComments().single(), index = 0))
            assertEquals(listOf(true, true), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress == Progress() }

            assertContains(sent[0], """"input":{"id":"issue","body":"- [x] a"}""")
            assertContains(sent[1], "updateIssueComment")
            assertEquals(listOf(true, true), viewModel.shownTasks())
        }

    @Test
    fun revertsTaskWhenOffline() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()
            isOffline = true

            viewModel.perform(IssueAction.ToggleTask(issue.body, index = 0))
            assertEquals(listOf(true, false), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(false, false), viewModel.shownTasks())
        }

    @Test
    fun setsReaction() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.SetReaction("issue", ReactionKind.Heart, isOn = true))

            assertEquals(
                listOf(Reaction(ReactionKind.Heart, 1, isMine = true)),
                viewModel.state.value.issue
                    ?.body
                    ?.reactions
                    ?.items,
            )
            val _ = viewModel.state.first { it.progress == Progress() }
            assertContains(sent.single(), """"subjectId":"issue","content":"HEART"""")
        }

    /** コメントはすぐに見えなくなり、数も減る。消せなければ、元の所に戻す */
    @Test
    fun deletesCommentAtOnceAndRevertsWhenOffline() =
        runTest {
            comments += "- [ ] c"
            val viewModel = viewModel()
            viewModel.load()
            val (newer, older) = viewModel.shownComments()
            val target = newer.deletable!!

            isOffline = true
            viewModel.perform(IssueAction.DeleteComment(target))
            assertEquals(listOf(older), viewModel.shownComments())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(listOf(newer, older), viewModel.shownComments())

            isOffline = false
            viewModel.perform(IssueAction.DeleteComment(target))
            val done = viewModel.state.first { it.progress == Progress() }
            assertContains(sent.single(), "deleteIssueComment")
            assertContains(sent.single(), """"input":{"id":"${newer.id}"}""")
            assertEquals(listOf(older), viewModel.shownComments())
            assertEquals(1, done.timeline.commentCount)
        }

    @Test
    fun sendsAndShowsComment() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.Send(" \n"))
            viewModel.perform(IssueAction.Send("  直しました\n"))
            val done = viewModel.state.first { it.progress == Progress() && it.sentTo != null }

            // 前後の空白と、空白だけの文は送らない
            assertContains(sent.single(), """"input":{"subjectId":"issue","body":"直しました"}""")
            assertEquals(Recipient.Whole, done.sentTo)
            assertEquals(listOf("comment-1", "comment-0"), done.timeline.comments.map { it.id })
            viewModel.perform(IssueAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    /** 送れなければ書いた文を残し、送った後の読み直しだけが失敗したときは、もう一度送らせない */
    @Test
    fun keepsDraftOnlyWhenSendingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            isOffline = true
            viewModel.perform(IssueAction.Send("直しました"))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertNull(failed.sentTo)

            isOffline = false
            error = "rate limited"
            viewModel.perform(IssueAction.Send("直しました"))
            val sent = viewModel.state.first { it.progress.error == "rate limited" && !it.progress.isChanging }
            assertEquals(Recipient.Whole, sent.sentTo)
        }

    /** コメントの数に関わらず、本文は 1 回の問い合わせで見せる */
    @Test
    fun showsBodyBeforeComments() =
        runTest {
            val slow = CompletableDeferred<Unit>().also { gate = it }
            val viewModel = viewModel()

            viewModel.refresh(byUser = false)
            val shown = viewModel.state.first { it.issue != null }
            assertNull(shown.timeline.list)

            slow.complete(Unit)
            assertEquals(
                1,
                viewModel.state
                    .first { it.timeline.list != null }
                    .timeline.comments.size,
            )
        }

    /** コメントを読めなくても、後から届いた本文は見せる */
    @Test
    fun showsBodyEvenWhenCommentsFail() =
        runTest {
            timelineError = "rate limited"
            val slow = CompletableDeferred<Unit>().also { bodyGate = it }
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            // 通信を待つ上限より短い間だけ進める
            advanceTimeBy(1.seconds)

            slow.complete(Unit)
            val failed = viewModel.state.first { it.progress.error != null }

            assertEquals("rate limited" to "issue", failed.progress.error to failed.issue?.id)
        }

    /** 下まで送るたびに続きを読む。画面に戻ったときは、先頭だけを読み直して、読んだ続きを残す */
    @Test
    fun readsCommentsLittleByLittle() =
        runTest {
            addComments(5)
            val viewModel = viewModel()
            viewModel.load()
            assertEquals(listOf("comment-4", "comment-3"), viewModel.shownComments().map { it.id })
            assertEquals(5, viewModel.state.value.timeline.commentCount)
            assertEquals(1, reads.size)

            viewModel.readMore(4)
            viewModel.readMore(5)
            assertEquals(3, reads.size)

            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(5 to 4, viewModel.shownComments().size to reads.size)

            // 期限の切れた画像は、続きのコメントにもある
            viewModel.renewImages()
            advanceUntilIdle()
            assertEquals(5 to 7, viewModel.shownComments().size to reads.size)
        }

    /** 古い順では、続きを残していても、送ったコメントの所まで読む */
    @Test
    fun readsToSentCommentInOldestOrder() =
        runTest {
            addComments(5)
            settings.update { it.copy(activityOrder = ActivityOrder.OldestFirst) }
            val viewModel = viewModel()
            viewModel.load()
            assertEquals(listOf("comment-0", "comment-1"), viewModel.shownComments().map { it.id })
            assertNull(viewModel.state.value.timeline.newestComment)
            // 続きを読んでいなければ、画面に戻っても、増えるものは無い
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(1, reads.size)

            viewModel.perform(IssueAction.Send("直しました"))
            val done = viewModel.state.first { it.progress == Progress() && it.sentTo != null }

            assertEquals(List(6) { "comment-$it" }, done.timeline.comments.map { it.id })
            assertEquals("comment-5", done.timeline.newestComment?.id)
        }

    /** すべて読んでいれば、読み直すのを待たずに並べ替える。選んだ順は、次に開いた Issue でも使う */
    @Test
    fun arrangesWithoutWaiting() =
        runTest {
            addComments(3)
            pageSize = 30
            val viewModel = viewModel()
            viewModel.load()
            val slow = CompletableDeferred<Unit>().also { gate = it }

            viewModel.perform(IssueAction.Arrange(ActivityOrder.OldestFirst))
            val arranged = viewModel.state.first { it.timeline.order == ActivityOrder.OldestFirst }

            val ids = List(3) { "comment-$it" }
            assertEquals(ids, arranged.timeline.comments.map { it.id })
            slow.complete(Unit)
            advanceUntilIdle()
            assertEquals(ids, viewModel.shownComments().map { it.id })
            assertEquals(
                ActivityOrder.OldestFirst,
                viewModel()
                    .state.value.timeline.order,
            )
        }

    /** 続きを残したまま並べ替えると、逆の端から読む */
    @Test
    fun readsFromOtherEndWhenArranged() =
        runTest {
            addComments(5)
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.Arrange(ActivityOrder.OldestFirst))
            advanceUntilIdle()

            assertEquals(listOf("comment-0", "comment-1"), viewModel.shownComments().map { it.id })
        }

    @Test
    fun findsPeopleToMention() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.FindPeople(""))

            val found = viewModel.state.first { it.people.size == 2 }
            assertEquals(listOf("hana-k", "ren-m"), found.people.map { it.login })
        }

    /** 属性を変えると、出来事が加わる */
    @Test
    fun readsEventsAfterSettingAttribute() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.Attribute(AttributeAction.FindLabels))
            val found = viewModel.state.first { !it.attributeChoices.labels.isSearching }
            val label =
                found.attributeChoices.labels.items
                    .single()
            viewModel.perform(IssueAction.Attribute(AttributeAction.SetLabel(label, isOn = true)))
            assertEquals(listOf("enhancement", "bug"), viewModel.shownLabels())

            advanceUntilIdle()
            assertEquals(listOf("enhancement", "bug"), viewModel.shownLabels())
            assertContains(sent.single(), """"labelIds":["label-2"]""")
            assertEquals(2, reads.size)
        }

    /** 項目は応答を待たずに変え、送れなければ元に戻す。変えた後は、出来事を読み足す */
    @Test
    fun setsField() =
        runTest {
            val viewModel = viewModel()
            val field =
                viewModel
                    .load()
                    .fields.items
                    .single()

            viewModel.perform(IssueAction.SetField(field, FieldValue.Number(5.0)))
            assertEquals(FieldValue.Number(5.0), viewModel.shownField())
            advanceUntilIdle()
            assertContains(sent.single(), """"fieldId":"estimate","numberValue":5.0""")
            assertEquals(2, reads.size)

            isOffline = true
            viewModel.perform(IssueAction.SetField(field, value = null))
            assertEquals(null, viewModel.shownField())
            advanceUntilIdle()
            assertEquals(FieldValue.Number(5.0), viewModel.shownField())
        }

    private fun IssueViewModel.shownField() =
        state.value.issue
            ?.fields
            ?.items
            ?.single()
            ?.value

    private fun IssueViewModel.shownLabels() =
        state.value.issue
            ?.attributes
            ?.labels
            ?.map { it.name }

    @IgnorableReturnValue
    private suspend fun IssueViewModel.load(): Issue {
        refresh(byUser = false)
        return state.first { it.issue != null && it.timeline.list != null && it.progress == Progress() }.issue!!
    }

    private fun IssueViewModel.shownComments() = state.value.timeline.comments

    private suspend fun IssueViewModel.readMore(count: Int) {
        perform(IssueAction.ReadMore)
        val _ = state.first { it.timeline.comments.size == count }
    }

    /** 本文と 1 つ目のコメントの、1 つ目のチェックボックス */
    private fun IssueViewModel.shownTasks(): List<Boolean> {
        val issue = state.value.issue!!
        return listOf(issue.body, shownComments().last()).map { it.isFirstTaskDone() }
    }

    private fun Post.isFirstTaskDone() = body.tasks().first().isDone

    /** 書き換えた文を保存すると、画面を読み直し、入力欄を閉じる */
    @Test
    fun savesEditedText() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()
            val body = EditableBody(EditableBody.Kind.Issue, "issue")

            viewModel.perform(IssueAction.Edit(SourceAction.Open(body)))
            val opened = viewModel.state.first { it.opened != null }.opened!!
            assertEquals(body, opened.body)
            val text = opened.text.copy(body = "- [x] 書き換えた項目")
            viewModel.perform(IssueAction.Edit(SourceAction.Save(body, opened.text, text)))
            val done = viewModel.state.first { it.sentTo != null && it.progress == Progress() }

            assertEquals(Recipient.Source(body), done.sentTo)
            assertNull(done.opened)
            assertEquals(listOf(true, false), viewModel.shownTasks())
            viewModel.perform(IssueAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    private suspend fun viewModel(): IssueViewModel {
        val gitHub =
            fakeGitHub { request ->
                if (isOffline) throw IOException("接続できない")
                when {
                    "mutation" in request -> {
                        change(request)
                        """{"data": {}}"""
                    }

                    error != null -> {
                        """{"errors": [{"message": "$error"}]}"""
                    }

                    "participants" in request -> {
                        RELATED
                    }

                    "labels(first: 100, after" in request -> {
                        LABELS
                    }

                    "hasNumber" in request -> {
                        """{"data": {"repository": {"issues": ${nodes(relatedNode("original", 5, "Original issue"))}}}}"""
                    }

                    "nodes(ids" in request -> {
                        """{"data": {"nodes": []}}"""
                    }

                    "timelineItems(" in request -> {
                        answerTimeline(request)
                    }

                    "issueFieldValues" in request -> {
                        FIELDS
                    }

                    "planningStatuses" in request -> {
                        statusResponse(status)
                    }

                    "node(id" in request -> {
                        bodyResponse(if (""""id":"issue"""" in request) body else comments.first())
                    }

                    else -> {
                        bodyGate?.await()
                        issueResponse(bodyHtml = taskHtml(body))
                    }
                }
            }
        return IssueViewModel(
            IssueRef("toga4", "octavo", 12),
            IssueApi(gitHub),
            TimelineApi(gitHub),
            IssueChoiceApis(
                AttributeApis(gitHub),
                RelationApis(gitHub),
                ItemControlApi(gitHub),
                ProjectItemApi(gitHub),
                IssueMoveApi(gitHub),
                PeopleApi(gitHub),
            ),
            settings,
        )
    }

    private fun change(request: String) {
        sent += request
        val text = Body.find(request)?.groupValues?.get(1)
        when {
            "setIssueStatus" in request -> status = StatusId.find(request)!!.groupValues[1]
            "updateIssueComment" in request -> comments[0] = text!!
            "updateIssue(" in request -> body = text!!
            "addComment" in request -> comments += text!!
        }
    }

    /** 1 ページに 2 件ずつの、[count] 件のコメントにする */
    private fun addComments(count: Int) {
        pageSize = 2
        repeat(count - 1) { comments += "Comment" }
    }

    private suspend fun answerTimeline(request: String): String {
        reads += request
        gate?.await()
        return timelineError?.let { """{"errors": [{"message": "$it"}]}""" } ?: timelinePage(request)
    }

    /** 続きの位置は、前のページとの境になる番号である */
    private fun timelinePage(request: String): String {
        val isFromLast = "timelineItems(last" in request
        val after =
            After
                .find(request)
                ?.groupValues
                ?.get(1)
                ?.toInt()
        val rest = comments.indices.let { if (isFromLast) it.take(after ?: it.count()) else it.drop(after ?: 0) }
        val page = if (isFromLast) rest.takeLast(pageSize) else rest.take(pageSize)
        val next = if (isFromLast) page.first() else page.last() + 1
        val nodes =
            page.map { index ->
                val text = comments[index]
                commentNode("comment-$index", if (index == 0) taskHtml(text) else text, canUpdate = true)
            }
        return issueTimelineResponse(
            *nodes.toTypedArray(),
            next = "$next".takeIf { page.size < rest.size },
            commentCount = comments.size,
        )
    }

    private companion object {
        val Body = Regex(""""body":"([^"]*)"""")
        val After = Regex(""""after":"([^"]*)"""")
        val StatusId = Regex(""""statusId":"([^"]*)"""")
        const val FIELDS =
            """{"data": {"repository": {
                "issueFields": {"pageInfo": {"hasNextPage": false}, "nodes": [
                  {"__typename": "IssueFieldNumber", "id": "estimate", "name": "Estimate"}]},
                "issue": {"viewerCanSetFields": true,
                  "issueFieldValues": {"pageInfo": {"hasNextPage": false}, "nodes": [
                    {"field": {"id": "estimate", "name": "Estimate"}, "number": 3.0}]}}
            }}}"""
        val LABELS =
            """{"data": {"repository": {"labels": ${nodes(
                """{"id": "label-2", "name": "bug", "color": "d73a4a"}""",
            )}}}}"""
        const val RELATED =
            """{"data": {"viewer": {"login": "me"}, "repository": {"item": {"__typename": "Issue",
                "author": {"login": "hana-k"}, "participants": {"nodes": []}, "assignees": {"nodes": [{"login": "ren-m"}]}},
                "mentionableUsers": {"nodes": []}}}}"""
    }
}
