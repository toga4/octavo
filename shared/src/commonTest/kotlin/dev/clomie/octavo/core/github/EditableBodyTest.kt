package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class EditableBodyTest {
    private val sent = mutableListOf<String>()
    private var markdown = "- [ ] a"

    @Test
    fun sendsWholeBody() =
        runTest {
            toggle(EditableBody.Kind.ReviewComment)

            assertContains(sent.single(), "updatePullRequestReviewComment(input")
            assertContains(sent.single(), """"input":{"pullRequestReviewCommentId":"body-1","body":"- [x] a"}""")
        }

    /** テストの GitHub が、どの種類の変更もスキーマと照らす */
    @Test
    fun sendsEveryKind() =
        runTest {
            EditableBody.Kind.entries.forEach { toggle(it) }

            assertEquals(EditableBody.Kind.entries.size, sent.size)
        }

    /** 画面に見せた後でほかの人が書き換えた本文を、古い内容で上書きしない */
    @Test
    fun refusesWhenBodyIsChanged() =
        runTest {
            markdown = "- [ ] ほかの項目"

            val _ = assertFailsWith<GitHubException.Refused> { toggle(EditableBody.Kind.Pull) }

            assertEquals(emptyList(), sent)
        }

    /** GitHub の Web で書いた文は、改行が CRLF になる */
    @Test
    fun readsSourceWithLineFeeds() =
        runTest {
            markdown = "1 行目\\r\n2 行目"

            val source = gitHub().readSource(EditableBody(EditableBody.Kind.Comment, "body-1"))

            assertEquals(SourceText(title = null, "1 行目\n2 行目"), source)
        }

    /** 題名を持つ種類では、題名もスキーマと照らす */
    @Test
    fun sendsTitleOfEveryKind() =
        runTest {
            val kinds = EditableBody.Kind.entries.filter { it.hasTitle }
            kinds.forEach { gitHub().writeSource(EditableBody(it, "body-1"), SourceText("題名", "文")) }

            assertEquals(kinds.size, sent.count { """"title":"題名"""" in it })
        }

    @Test
    fun writesTitleOnlyWhereItExists() =
        runTest {
            gitHub().writeSource(EditableBody(EditableBody.Kind.Issue, "issue-1"), SourceText("Title", "Description"))
            gitHub().writeSource(EditableBody(EditableBody.Kind.Comment, "comment-1"), SourceText(null, "文"))

            assertContains(sent[0], """"input":{"id":"issue-1","title":"Title","body":"Description"}""")
            assertContains(sent[1], """"input":{"id":"comment-1","body":"文"}""")
        }

    private suspend fun toggle(kind: EditableBody.Kind) =
        gitHub().toggleTask(EditableBody(kind, "body-1"), listOf(MarkdownTask(isDone = false, "a")), index = 0)

    private suspend fun gitHub() =
        fakeGitHub { body ->
            if ("mutation" in body) {
                sent += body
                """{"data": {}}"""
            } else {
                bodyResponse(markdown)
            }
        }
}

/** 1 行に 1 つのチェックボックスがある [markdown] と、その HTML */
internal fun bodyResponse(markdown: String): String {
    val html = taskHtml(markdown).replace("\"", "\\\"")
    return """{"data": {"node": {"body": "${markdown.replace("\n", "\\n")}", "bodyHTML": "$html"}}}"""
}

internal fun taskHtml(markdown: String): String {
    val items =
        markdown.lines().joinToString("") { line ->
            val checked = if (line.startsWith("- [x]")) " checked" else ""
            """<li class="task-list-item"><input type="checkbox"$checked> ${line.drop("- [ ] ".length)}</li>"""
        }
    return "<ul>$items</ul>"
}
