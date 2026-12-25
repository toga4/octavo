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

    private suspend fun toggle(kind: EditableBody.Kind) =
        fakeGitHub { body ->
            if ("mutation" in body) {
                sent += body
                """{"data": {}}"""
            } else {
                bodyResponse(markdown)
            }
        }.toggleTask(EditableBody(kind, "body-1"), listOf(MarkdownTask(isDone = false, "a")), index = 0)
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
