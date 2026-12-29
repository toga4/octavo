package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.JobRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class JobGraphViewTest {
    private var state by mutableStateOf(RunUiState(TestRun))
    private val actions = mutableListOf<RunAction>()
    private val opened = mutableListOf<RunPage>()

    /** 続いて並ぶ行の端を押しても、隣の行のログを開かない */
    @Test
    fun opensLogOfTappedRow() =
        runComposeUiTest {
            show("jobs: { check: { uses: ./a.yaml }, end: { needs: check } }", "check / lint", "check / test")

            onNodeWithText("lint").performTouchInput { click(Offset(centerX, bottom - 1)) }
            onNodeWithText("test").performTouchInput { click(Offset(centerX, top + 1)) }

            assertEquals(
                listOf<RunPage>(RunPage.JobLog(JobRef(TestRun, 0)), RunPage.JobLog(JobRef(TestRun, 1))),
                opened,
            )
            // GitHub がまだ作っていないジョブには、ログが無い
            val _ = onNodeWithText("end").assertHasNoClickAction()
        }

    @Test
    fun unfoldsLongBox() =
        runComposeUiTest {
            val file = "jobs: { test: { strategy: { matrix: { n: [1] } } }, end: { needs: test } }"
            show(file, *Array(9) { "test (n$it)" })
            onAllNodesWithText("n8").assertCountEquals(0)

            onNodeWithText("Show 9 more").performClick()
            onNodeWithText("n8").assertIsDisplayed()

            onNodeWithText("Show less").performClick()
            onAllNodesWithText("n8").assertCountEquals(0)
        }

    /** 長く押したジョブの前後を目立たせ、もう一度長く押すと戻す。ログは開かない */
    @Test
    fun picksJobByLongPress() =
        runComposeUiTest {
            show("jobs: { build: {}, end: { needs: build } }", "build")
            val picked = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)

            onNodeWithText("build").performTouchInput { longClick() }
            onNode(picked and hasAnyDescendant(hasText("build"))).assertExists()

            // GitHub がまだ作っていないジョブも選べる
            onNodeWithText("end").performTouchInput { longClick() }
            onNode(picked and hasAnyDescendant(hasText("end"))).assertExists()

            onNodeWithText("end").performTouchInput { longClick() }
            onNode(picked).assertDoesNotExist()
            assertEquals(emptyList(), opened)
        }

    /** 全画面の図から移った画面を閉じたときは、実行の画面に戻る */
    @Test
    fun closesFullScreenWhenOpeningLog() =
        runComposeUiTest {
            show("jobs: { build: {}, end: { needs: build } }", "build")

            onNodeWithContentDescription("Full screen").performClick()
            onAllNodesWithContentDescription("Close").assertCountEquals(1)
            onAllNodesWithText("build")[1].performClick()
            mainClock.advanceTimeBy(1_000)

            assertEquals(listOf<RunPage>(RunPage.JobLog(JobRef(TestRun, 0))), opened)
            onAllNodesWithContentDescription("Close").assertCountEquals(0)
        }

    /** 全画面では、行の上でも、画像と同じように 2 回押して拡大する */
    @Test
    fun zoomsOnDoubleTapOverRow() =
        runComposeUiTest {
            show("jobs: { build: {}, end: { needs: build } }", "build")
            onNodeWithContentDescription("Full screen").performClick()
            val before = onAllNodesWithText("build")[1].fetchSemanticsNode().boundsInRoot.width

            onAllNodesWithText("build")[1].performTouchInput { doubleClick() }
            mainClock.advanceTimeBy(2_000)

            assertEquals(emptyList(), opened)
            assertTrue(onAllNodesWithText("build")[1].fetchSemanticsNode().boundsInRoot.width > before * 1.5f)
        }

    @Test
    fun switchesBetweenListAndGraph() =
        runComposeUiTest {
            show("jobs: { build: {}, end: { needs: build } }", "build")
            onNodeWithContentDescription("View as list").performClick()

            state = state.copy(showsGraph = false)
            onAllNodesWithText("end").assertCountEquals(0)
            onNodeWithContentDescription("View as graph").performClick()

            assertEquals(listOf<RunAction>(RunAction.ShowGraph(false), RunAction.ShowGraph(true)), actions)
        }

    /** 図を選んでいても、失敗の原因を読み、そのジョブを再実行できる */
    @Test
    fun listsFailedJobsUnderGraph() =
        runComposeUiTest {
            show(
                "jobs: { build: {}, lint: {}, end: { needs: [build, lint] } }",
                "build",
                "lint",
                failed = setOf("lint"),
            )

            onAllNodesWithText("build").assertCountEquals(1)
            onAllNodesWithText("lint").assertCountEquals(2)
            onAllNodesWithContentDescription("Re-run job").assertCountEquals(1)
            assertEquals(listOf<RunAction>(RunAction.Show(state.run!!.failed.single())), actions)
        }

    /** 図を選んでいても、図を作れない実行は一覧で見せる */
    @Test
    fun showsListWithoutPlan() =
        runComposeUiTest {
            show("name: CI", "build", "lint")

            onNodeWithText("lint").performClick()

            assertEquals(listOf<RunPage>(RunPage.JobLog(JobRef(TestRun, 1))), opened)
            onAllNodesWithContentDescription("View as list").assertCountEquals(0)
        }

    /** ファイルから始めたものでない実行では、ブラウザで開く */
    @Test
    fun opensWorkflowFile() =
        runComposeUiTest {
            show("name: CI", "build")
            openWorkflowFile()
            val file = CodePlace(TestRun.repository, "7be20d1", ".github/workflows/ci.yaml")
            runOnIdle { state = state.copy(run = state.run?.copy(file = file)) }
            openWorkflowFile()

            assertEquals(listOf(RunPage.Web("${TestRun.url}/workflow"), RunPage.File(file, lines = null)), opened)
        }

    private fun ComposeUiTest.openWorkflowFile() {
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Workflow file").performClick()
    }

    private fun ComposeUiTest.show(
        file: String,
        vararg jobs: String,
        failed: Set<String> = emptySet(),
    ) {
        state =
            RunUiState(
                TestRun,
                run = testRun(*jobs, state = RunState.Running, failed = failed),
                plan = readJobPlan(file),
                showsGraph = true,
            )
        setContent {
            OctavoTheme {
                RunScreen(
                    state,
                    onPerform = { actions += it },
                    onRefresh = {},
                    onBack = {},
                    onOpen = { opened += it },
                    onShare = {},
                    onCopy = {},
                    modifier = Modifier.size(412.dp, 915.dp),
                )
            }
        }
    }
}
