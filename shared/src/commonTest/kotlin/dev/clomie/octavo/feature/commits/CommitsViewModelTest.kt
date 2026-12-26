package dev.clomie.octavo.feature.commits

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.commit.PullHistoryApi
import dev.clomie.octavo.core.commit.commitNode
import dev.clomie.octavo.core.commit.commitsResponse
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalCoroutinesApi::class)
class CommitsViewModelTest : ViewModelTest() {
    /** 読み直しに失敗しても、前に読んだコミットを残す */
    @Test
    fun keepsCommitsWhenOffline() =
        runTest {
            var isOffline = false
            val gitHub =
                fakeGitHub {
                    if (isOffline) throw IOException("接続できない")
                    commitsResponse(commitNode("old"), commitNode("head"))
                }
            val viewModel = CommitsViewModel(PullRequestRef("toga4", "octavo", 42), PullHistoryApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            isOffline = true
            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertNotNull(viewModel.state.value.progress.error)
            assertEquals(
                listOf("head", "old"),
                viewModel.state.value.commits
                    ?.map { it.sha },
            )
        }
}
