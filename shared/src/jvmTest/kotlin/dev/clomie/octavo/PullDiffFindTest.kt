package dev.clomie.octavo

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.feature.diff.DiffAction
import dev.clomie.octavo.feature.diff.DiffSamples
import dev.clomie.octavo.feature.diff.NoteAction
import dev.clomie.octavo.feature.diff.finding
import dev.clomie.octavo.feature.diff.select
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** PR の差分の中を探しながら、見つけた行にコメントを付ける */
@OptIn(ExperimentalTestApi::class)
class PullDiffFindTest {
    private var diff by mutableStateOf(DiffSamples.state(DiffSamples.files).finding("rowColor"))
    private val back = DirectNavigationEventInput()

    /** コメントを書いている間は検索欄を隠し、書き終えたら、同じ所から探し続ける。「戻る」は、入力欄、検索の順に閉じる */
    @Test
    fun keepsFindingWhileNoting() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("Close search").assertIsDisplayed()

            onNode(isSelectable() and hasText("Row(Modifier.background(rowColor", substring = true))
                .performTouchInput { click() }
            waitForIdle()
            assertNotNull(diff.selection)
            onNodeWithContentDescription("Close search").assertIsNotDisplayed()
            onNodeWithContentDescription("Next match").assertDoesNotExist()

            goBack()
            assertNull(diff.selection)
            assertEquals("rowColor", diff.found.word)
            onNodeWithContentDescription("Close search").assertIsDisplayed()
            onNodeWithContentDescription("Next match").performClick()
            assertEquals(1, diff.found.current)

            goBack()
            assertNull(diff.found.word)
        }

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private fun perform(action: DiffAction) {
        when (action) {
            is NoteAction.SelectLine -> {
                diff = diff.select(action.path, action.row)
            }

            is NoteAction.ClearSelection -> {
                diff = diff.copy(selection = null)
            }

            is DiffAction.Find -> {
                perform(action.action)
            }

            else -> {}
        }
    }

    private fun perform(action: FindAction) {
        when (action) {
            is FindAction.Search -> {}

            is FindAction.Move -> {
                diff = diff.copy(found = diff.found.move(action.distance))
            }

            FindAction.Close -> {
                diff = diff.copy(found = Finding())
            }
        }
    }

    private fun ComposeUiTest.show() =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme {
                PullDiffStage(diff, DiffSamples.talks(), ::perform, Modifier.size(412.dp, 915.dp))
            }
        }
}
