package dev.clomie.octavo.feature.job

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.github.FileTail
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.isVerticalList
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
            // 初めから、ステップの見出しに隠れない位置に見せる
            assertTrue(topOf("Error: 1 つ目") > topOf("Run ./gradlew test") + 100)

            onNodeWithContentDescription("Next error").performClick()
            state = state.move(1)

            waitForOne(hasText("Error: 2 つ目"))
            onNodeWithText("Error: 2 つ目").assertIsDisplayed()
            onNodeWithText("Run ./gradlew test").assertIsDisplayed()
            assertEquals(listOf<JobAction>(JobAction.Find(FindAction.Move(1))), actions)
        }

    /** 選んだ行が画面の外へ出ても、落ちない */
    @Test
    fun scrollsWithSelectedText() =
        runComposeUiTest {
            show()
            waitForOne(hasText("Error: 1 つ目"))
            onNodeWithText("Error: 1 つ目").performTouchInput { longClick() }

            repeat(5) { onNode(isVerticalList()).performTouchInput { swipeUp() } }
            state = state.move(1)
            waitForOne(hasText("Error: 2 つ目"))
            state = state.toggleStep(1)

            waitForOne(hasText("Run ./gradlew test"))
        }

    @Test
    fun searchesWhileTyping() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("Search logs").performClick()
            state = state.finding("")
            waitForIdle()

            onNodeWithContentDescription("Search logs").performTextInput("つ目")
            waitForIdle()

            assertEquals(JobAction.Find(FindAction.Search("つ目")), actions.last())
        }

    /** 横に送る表示では、どの行を送っても、すべての行が一緒に動く */
    @Test
    fun scrollsLinesSideways() =
        runComposeUiTest {
            state = longState().copy(lineDisplay = LineDisplay.Scroll)
            show()
            waitForOne(hasText("Error: 1 つ目"))
            assertEquals(1, layoutOf(WIDE_LINE).lineCount)
            val before = leftOf(OTHER_LINE)

            onNodeWithText("Error: 1 つ目").performTouchInput {
                swipe(centerLeft + Offset(250f, 0f), centerLeft + Offset(50f, 0f), durationMillis = 400)
            }
            waitForIdle()

            assertTrue(leftOf(OTHER_LINE) < before - 100)
            assertEquals(leftOf(OTHER_LINE), leftOf(WIDE_LINE), absoluteTolerance = 0.1f)
        }

    /** 見つけた言葉が画面の右の外にあれば、見える位置まで横に送る */
    @Test
    fun revealsFoundWordSideways() =
        runComposeUiTest {
            state = longState().copy(lineDisplay = LineDisplay.Scroll)
            show()
            waitForOne(hasText("Error: 1 つ目"))

            state = state.finding(NEEDLE)
            waitForIdle()

            val layout = layoutOf(WIDE_LINE)
            val word = leftOf(WIDE_LINE) + layout.getHorizontalPosition(WIDE_LINE.indexOf(NEEDLE), true)
            assertTrue(word > 0 && word < onRoot().fetchSemanticsNode().size.width, "言葉の左端が $word にある")
        }

    /** 文の無いエラーの行へ移っても落ちない */
    @Test
    fun movesToEmptyError() =
        runComposeUiTest {
            state = longState(secondError = "")
            show()
            waitForOne(hasText("Error: 1 つ目"))

            state = state.move(1)

            waitForOne(hasText("line 349"))
            onNodeWithText("line 349").assertIsDisplayed()
        }

    @Test
    fun switchesLineDisplay() =
        runComposeUiTest {
            show()

            onNodeWithContentDescription("Scroll long lines").performClick()

            assertEquals(listOf<JobAction>(JobAction.SelectLineDisplay(LineDisplay.Scroll)), actions)
        }

    private fun ComposeUiTest.topOf(text: String): Float = onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    private fun ComposeUiTest.leftOf(text: String): Float = onNodeWithText(text).fetchSemanticsNode().positionInRoot.x

    private fun ComposeUiTest.layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = onNodeWithText(text).fetchSemanticsNode()
        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                JobScreen(
                    state,
                    { actions += it },
                    onRefresh = {},
                    onBack = {},
                    onOpenRun = {},
                    onOpenInBrowser = {},
                    onShare = {},
                )
            }
        }

    private fun longState(secondError: String = "2 つ目"): JobUiState {
        val start = Instant.parse("2026-01-01T00:00:10Z")
        val steps = listOf(Step(1, "Run ./gradlew test", RunState.Failed, start, start))
        val job = Job(REF, "job", "test", "CI", 1, RunState.Failed, start, start, steps)
        val lines =
            List(400) { "2026-01-01T00:00:10.0Z line $it" }.toMutableList().also {
                it[150] = "2026-01-01T00:00:10.0Z ##[error]1 つ目"
                it[151] = "2026-01-01T00:00:10.0Z $WIDE_LINE"
                it[152] = "2026-01-01T00:00:10.0Z $OTHER_LINE"
                it[350] = "2026-01-01T00:00:10.0Z ##[error]$secondError"
            }
        return JobUiState(REF)
            .show(JobPage(job, runNumber = 1, lastAttempt = 1, isRunActive = false))
            .show(readJobLog(FileTail(lines.joinToString("\n"), isCut = false), steps))
    }

    private companion object {
        val REF = JobRef(RunRef(RepositoryRef("toga4", "octavo"), 5000), 7)
        const val NEEDLE = "needle"

        /** 画面の幅に収まらない行 */
        val WIDE_LINE = "wide ".repeat(80) + NEEDLE + " wide".repeat(80)
        val OTHER_LINE = "other ".repeat(80).trim()
    }
}
