package dev.clomie.octavo.feature.diff

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CommitsSheetScreens {
    private val loaded = CommitsUiState(DiffSamples.ref, CommitSamples.commits)
    private val picked = mutableListOf<CommitRange?>()

    @Test
    fun all() = render("commits", loaded)

    /** 続いた 2 つを見ている */
    @Test
    fun range() = render("commits-range-light", loaded, CommitSamples.picker(0, 1).commits.range, darkTheme = false)

    /** 前回のレビューの後の変更を見ている */
    @Test
    fun sinceReview() {
        val state = loaded.copy(reviewed = CommitSamples.commits[2].sha)
        val since = PickedCommits(state.commits, range = null, state.reviewed).sinceReview
        render("commits-since-review", state, since?.range)
    }

    /** 前回のレビューの後に、変更が無い */
    @Test
    fun nothingNew() = render("commits-nothing-new", loaded.copy(reviewed = CommitSamples.SHA), darkTheme = false)

    @Test
    fun failed() = render("commits-failed", CommitsUiState(DiffSamples.ref, progress = Progress(error = "通信に失敗した")))

    @Test
    fun picksOne() =
        runComposeUiTest {
            show()

            onNodeWithText(CommitSamples.commits[1].title).performClick()

            assertEquals(listOf<CommitRange?>(CommitRange("c93f5a81d0e6b47be20d")), picked)
        }

    /** 長く押したコミットから、次に押したコミットまでをまとめて選ぶ */
    @Test
    fun picksRange() =
        runComposeUiTest {
            show()

            onNodeWithText(CommitSamples.commits[2].title).performTouchInput { longClick() }
            onNodeWithText("Tap the other end").assertIsDisplayed()
            assertEquals(emptyList(), picked)
            onNodeWithText(CommitSamples.commits[0].title).performClick()

            val range = CommitRange(CommitSamples.SHA, "5d1e0aa1c93f5a81d0e6", previous = "1d0e6b47be20d1c93f5a")
            assertEquals(listOf<CommitRange?>(range), picked)
        }

    @Test
    fun picksSinceReview() =
        runComposeUiTest {
            show(loaded.copy(reviewed = CommitSamples.commits[1].sha))

            onNodeWithText("Changes since your last review").performClick()

            assertEquals(
                listOf<CommitRange?>(CommitRange(CommitSamples.SHA, previous = "c93f5a81d0e6b47be20d")),
                picked,
            )
        }

    /** 選ぶと、すべての変更を見せてしまう */
    @Test
    fun doesNotPickNothing() =
        runComposeUiTest {
            show(loaded.copy(reviewed = CommitSamples.SHA))

            onNodeWithText("Changes since your last review").performClick()

            assertEquals(emptyList(), picked)
        }

    private fun ComposeUiTest.show(state: CommitsUiState = loaded) =
        setContent {
            OctavoTheme {
                CommitsSheet(state, range = null, onRetry = {}, onPick = { picked += it }, onClose = {})
            }
        }

    private fun render(
        name: String,
        state: CommitsUiState,
        range: CommitRange? = null,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        CommitsSheet(state, range, onRetry = {}, onPick = {}, onClose = {}, now = TalkSamples.now)
    }
}
