package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModelTest : ViewModelTest() {
    private var response = timelineResponse(happenedNode("LockedEvent", "a"))

    /** 変更を送り終えたら、途中の読み込みをやめて、変わった後の出来事を読む */
    @Test
    fun readsAgainAfterChange() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            runCurrent()

            response = timelineResponse(happenedNode("LockedEvent", "a"), happenedNode("UnlockedEvent", "b"))
            viewModel.reload()
            val changed = viewModel.state.first { it.activities?.size == 2 }

            assertEquals(listOf("a", "b"), changed.activities?.map { it.id })
        }

    @Test
    fun keepsActivitiesWhenReloadingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val shown = viewModel.state.first { it.activities != null && it.progress == Progress() }

            response = """{"errors": [{"message": "rate limited"}]}"""
            viewModel.refresh(byUser = false)
            val failed = viewModel.state.first { it.error != null }

            assertEquals("rate limited", failed.error)
            assertEquals(shown.activities, failed.activities)
        }

    private suspend fun viewModel() =
        TimelineViewModel(
            IssueRef("toga4", "octavo", 12),
            TimelineApi(
                fakeGitHub { response },
            ),
        )
}
