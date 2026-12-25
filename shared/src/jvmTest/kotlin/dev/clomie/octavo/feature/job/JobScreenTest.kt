package dev.clomie.octavo.feature.job

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.FileTail
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class JobScreenTest {
    private val actions = mutableListOf<JobAction>()
    private var state by mutableStateOf(longState())

    /** 初めに最初のエラーを見せ、右下のボタンで次のエラーへ移る。ステップの見出しは上に残る */
    @Test
    fun movesToErrors() =
        runComposeUiTest {
            show()
            waitForOne(hasText("Error: 1 つ目"))
            onNodeWithText("Error: 1 つ目").assertIsDisplayed()

            onNodeWithContentDescription("次のエラー").performClick()
            state = state.move(1)

            waitForOne(hasText("Error: 2 つ目"))
            onNodeWithText("Error: 2 つ目").assertIsDisplayed()
            onNodeWithText("Run ./gradlew test").assertIsDisplayed()
            assertEquals(listOf<JobAction>(JobAction.Move(1)), actions)
        }

    /** 選んだ行が画面の外へ出ても、落ちない */
    @Test
    fun scrollsWithSelectedText() =
        runComposeUiTest {
            show()
            waitForOne(hasText("Error: 1 つ目"))
            onNodeWithText("Error: 1 つ目").performTouchInput { longClick() }

            repeat(5) { onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() } }
            state = state.move(1)
            waitForOne(hasText("Error: 2 つ目"))
            state = state.toggleStep(1)

            waitForOne(hasText("Run ./gradlew test"))
        }

    @Test
    fun searchesWhileTyping() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("ログの中を探す").performClick()
            state = state.copy(search = LogSearch(""))
            waitForIdle()

            onNodeWithContentDescription("ログの中を探す").performTextInput("つ目")
            waitForIdle()

            assertEquals(JobAction.Search("つ目"), actions.last())
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                JobScreen(state, { actions += it }, onRefresh = {}, onBack = {}, onOpenRun = {}, onOpenInBrowser = {})
            }
        }

    private fun longState(): JobUiState {
        val start = Instant.parse("2026-01-01T00:00:10Z")
        val steps = listOf(Step(1, "Run ./gradlew test", RunState.Failed, start, start))
        val job = Job(REF, "job", "test", "CI", 1, RunState.Failed, start, start, steps)
        val lines =
            List(400) { "2026-01-01T00:00:10.0Z line $it" }.toMutableList().also {
                it[150] = "2026-01-01T00:00:10.0Z ##[error]1 つ目"
                it[350] = "2026-01-01T00:00:10.0Z ##[error]2 つ目"
            }
        return JobUiState(REF)
            .show(JobPage(job, runNumber = 1, lastAttempt = 1, isRunActive = false))
            .show(readJobLog(FileTail(lines.joinToString("\n"), isCut = false), steps))
    }

    private companion object {
        val REF = JobRef(RunRef(RepositoryRef("toga4", "octavo"), 5000), 7)
    }
}
