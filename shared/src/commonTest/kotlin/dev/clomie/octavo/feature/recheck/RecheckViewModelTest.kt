package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class RecheckViewModelTest : ViewModelTest() {
    private var isOffline = false

    /** 読み直しに失敗しても、前に読んだコミットを残す */
    @Test
    fun keepsCommitsWhenOffline() =
        runTest {
            val gitHub =
                fakeGitHub {
                    if (isOffline) throw IOException("接続できない")
                    commitsResponse(commitNode("a"))
                }
            val viewModel = RecheckViewModel(PullRequestRef("toga4", "octavo", 42), CommitsApi(gitHub))
            viewModel.refresh(byUser = false)
            val _ = viewModel.state.first { it.commits != null && it.progress == Progress() }

            isOffline = true
            viewModel.refresh(byUser = true)
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isLoading }

            assertEquals(listOf("a"), failed.commits?.map { it.sha })
        }
}
