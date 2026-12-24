package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PullViewModelTest : ViewModelTest() {
    private var isDraft = true
    private var mutations = 0

    /** 変更を送っても、完了するまで応答を返さない */
    private var sent = CompletableDeferred(Unit)

    @Test
    fun showsNewStateAfterChange() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(PullAction.Ready)

            assertEquals(
                PullState.Open,
                viewModel.state
                    .first { it.pull?.state != PullState.Draft }
                    .pull
                    ?.state,
            )
        }

    @Test
    fun sendsChangeOnlyOnce() =
        runTest {
            val viewModel = loadedViewModel()
            sent = CompletableDeferred()

            viewModel.perform(PullAction.Ready)
            viewModel.state.first { it.progress.isChanging }
            // 変更の途中で画面に戻ると、読み直しも始まる
            viewModel.refresh(byUser = false)
            viewModel.perform(PullAction.Ready)
            sent.complete(Unit)
            viewModel.state.first { it.progress == Progress() && it.pull?.state == PullState.Open }

            assertEquals(1, mutations)
        }

    private suspend fun loadedViewModel(): PullViewModel {
        val gitHub =
            fakeGitHub { body ->
                if ("mutation" in body) {
                    mutations++
                    sent.await()
                    isDraft = false
                    """{"data":{"markPullRequestReadyForReview":{}}}"""
                } else {
                    pullResponse(isDraft = isDraft)
                }
            }
        val viewModel = PullViewModel(PullRequestRef("toga4", "octavo", 42), PullApi(gitHub))
        viewModel.refresh(byUser = false)
        viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }
}
