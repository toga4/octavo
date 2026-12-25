package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class TalkViewModelTest : ViewModelTest() {
    private var error: String? = null
    private var html = "本文"
    private val sent = mutableListOf<String>()

    @Test
    fun keepsTalksWhenReloadingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.talks != null && it.progress == Progress() }
            assertEquals(1, loaded.talks?.size)
            // PR 全体へのコメントは、解決するものではない
            assertEquals(0, loaded.unresolved?.size)

            error = "rate limited"
            viewModel.refresh(byUser = false)

            val failed = viewModel.state.first { it.progress.error != null }
            assertEquals("rate limited", failed.progress.error)
            assertEquals(loaded.talks, failed.talks)
        }

    @Test
    fun togglesTaskOfOnePost() =
        runTest {
            html = taskHtml(MARKDOWN)
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val post =
                viewModel.state
                    .first { it.talks != null && it.progress == Progress() }
                    .talks!!
                    .single()
                    .posts
                    .single()

            viewModel.toggleTask(post, index = 0)
            val toggled = viewModel.state.first { it.progress == Progress() }

            assertContains(sent.single(), """updateIssueComment""")
            assertContains(sent.single(), """"input":{"id":"a","body":"- [x] a"}""")
            val body =
                toggled.talks!!
                    .single()
                    .posts
                    .single()
                    .body
            assertEquals(listOf(MarkdownTask(isDone = true, "a")), body.tasks())
        }

    private suspend fun viewModel(): TalkViewModel {
        val gitHub =
            fakeGitHub { body ->
                if ("mutation" in body) {
                    sent += body
                    return@fakeGitHub """{"data": {}}"""
                }
                if ("node(id" in body) return@fakeGitHub bodyResponse(MARKDOWN)
                val list = if ("list: comments" in body) nodes(comment()) else nodes()
                error?.let { """{"errors": [{"message": "$it"}]}""" }
                    ?: """{"data": {"repository": {"pullRequest": {"list": $list}}}}"""
            }
        return TalkViewModel(PullRequestRef("toga4", "octavo", 42), TalkApi(gitHub))
    }

    private fun comment() =
        """{"id": "a", "createdAt": "2026-01-01T00:00:00Z", "bodyHTML": "${html.replace("\"", "\\\"")}",
            "isMinimized": false, "viewerCanUpdate": true}"""

    private companion object {
        const val MARKDOWN = "- [ ] a"
    }
}
