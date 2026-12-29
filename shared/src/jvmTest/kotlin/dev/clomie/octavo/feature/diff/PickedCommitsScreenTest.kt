package dev.clomie.octavo.feature.diff

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.feature.diff.CommitSamples.inPull
import kotlin.test.Test
import kotlin.test.assertEquals

/** PR の中で、選んだコミットの変更を見る */
@OptIn(ExperimentalTestApi::class)
class PickedCommitsScreenTest {
    /** PR の中では、前と後のコミットへ移れる。いちばん新しいコミットの後には移れない */
    @Test
    fun movesBetweenCommits() =
        runComposeUiTest {
            val picked = mutableListOf<CommitRange>()
            showPicked(CommitSamples.state().inPull(), CommitSamples.picker(0, onPick = { picked += it }))

            onNodeWithText("4/4").assertIsDisplayed()
            onNodeWithContentDescription("Next commit").assertIsNotEnabled()
            onNodeWithContentDescription("Previous commit").performClick()

            assertEquals(listOf(CommitRange("c93f5a81d0e6b47be20d")), picked)
        }

    /** まとめて見ているコミットを押すと、その 1 つだけにする */
    @Test
    fun narrowsRange() =
        runComposeUiTest {
            val picked = mutableListOf<CommitRange>()
            showPicked(CommitSamples.range(), CommitSamples.picker(0, 1, onPick = { picked += it }))

            onNodeWithText("2 commits").assertIsDisplayed()
            onNodeWithText("長い行の見せ方を設定で選べるようにする").performClick()

            assertEquals(listOf(CommitRange("c93f5a81d0e6b47be20d")), picked)
        }

    /** PR の先端までの変更なら、行にコメントを書ける。変更前の行は、PR の差分と番号が違うため選べない */
    @Test
    fun selectsLinesUpToHead() =
        runComposeUiTest {
            val actions = mutableListOf<DiffAction>()
            showPicked(CommitSamples.range().copy(isAtHead = true), CommitSamples.sinceReview) { actions += it }

            onNodeWithText("    softWrap: Boolean = true,").performClick()
            onNodeWithText("    display: LineDisplay,").performClick()

            val selected = actions.filterIsInstance<NoteAction.SelectLine>().map { it.row.line.text }
            assertEquals(listOf("    display: LineDisplay,"), selected)
        }

    /** 途中のコミットまでの変更は、行番号が PR の差分と違うため、コメントを書けない */
    @Test
    fun ignoresLinesBeforeHead() =
        runComposeUiTest {
            val actions = mutableListOf<DiffAction>()
            showPicked(CommitSamples.range(), CommitSamples.picker(1, 2)) { actions += it }

            onNodeWithText("    display: LineDisplay,").performClick()

            assertEquals(emptyList(), actions.filterIsInstance<NoteAction.SelectLine>())
        }

    private fun ComposeUiTest.showPicked(
        state: DiffUiState,
        picker: CommitPicker,
        onPerform: (DiffAction) -> Unit = {},
    ) = setContent {
        OctavoTheme { DiffStage(state, DiffSamples.talks(), onPerform, picker = picker) }
    }
}
