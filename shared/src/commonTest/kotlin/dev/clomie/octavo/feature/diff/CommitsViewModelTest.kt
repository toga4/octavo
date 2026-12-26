package dev.clomie.octavo.feature.diff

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

    /** 差分のタブを見せるたびには読まず、新しい push があったときだけ読み直す */
    @Test
    fun readsOnlyNewCommits() =
        runTest {
            val commits = mutableListOf(commitNode("old"), commitNode("head"))
            var count = 0
            val gitHub =
                fakeGitHub {
                    count++
                    commitsResponse(*commits.toTypedArray())
                }
            val viewModel = CommitsViewModel(PullRequestRef("toga4", "octavo", 42), PullHistoryApi(gitHub))

            for (head in listOf("", "head", "head")) {
                viewModel.show(head)
                advanceUntilIdle()
            }
            assertEquals(1, count)

            commits += commitNode("next")
            viewModel.show("next")
            advanceUntilIdle()
            assertEquals(2, count)
            assertEquals(
                "next",
                viewModel.state.value.commits
                    ?.first()
                    ?.sha,
            )
        }
}
