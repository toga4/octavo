package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TalkViewModelTest : ViewModelTest() {
    private var error: String? = null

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

    private suspend fun viewModel(): TalkViewModel {
        val gitHub =
            fakeGitHub { body ->
                val list = if ("list: comments" in body) nodes(COMMENT) else nodes()
                error?.let { """{"errors": [{"message": "$it"}]}""" }
                    ?: """{"data": {"repository": {"pullRequest": {"list": $list}}}}"""
            }
        return TalkViewModel(PullRequestRef("toga4", "octavo", 42), TalkApi(gitHub))
    }

    private companion object {
        const val COMMENT =
            """{"id": "a", "createdAt": "2026-01-01T00:00:00Z", "bodyHTML": "本文", "isMinimized": false}"""
    }
}
