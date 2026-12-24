package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.DisplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals

/** 一覧の位置を動かす操作を確かめる */
@OptIn(ExperimentalTestApi::class)
class DiffScreenTest {
    private var state by mutableStateOf(DiffSamples.state(DiffSamples.large))

    private fun perform(action: DiffAction) {
        when (action) {
            is DiffAction.ToggleFile -> {
                update(action.path) { it.copy(isOpen = !it.isOpen) }
            }

            is DiffAction.ToggleViewed -> {
                update(action.path) { it.copy(isViewed = !it.isViewed, isOpen = it.isViewed) }
            }

            is DiffAction.Show -> {
                state = state.copy(target = action.path)
            }

            is DiffAction.TargetShown -> {
                state = state.copy(target = null)
            }

            else -> {}
        }
    }

    private fun update(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) {
        state = state.copy(files = state.files.map { if (it.file.path == path) transform(it) else it })
    }

    @Test
    fun movesToSelectedFile() =
        runComposeUiTest {
            showDiff()
            onNodeWithContentDescription("ファイル", useUnmergedTree = true).performClick()
            list().performScrollToNode(hasText("Feature200.kt", substring = true))

            onNodeWithText("Feature200.kt", substring = true).performClick()

            waitForIdle()
            assertEquals(HEADER_TOP, top("Feature200.kt"))
        }

    @Test
    fun keepsPositionWhenFileIsFolded() =
        runComposeUiTest {
            showDiff()
            val path = state.files[29].file.path
            // ファイルの途中まで進む
            val sections = state.sections()
            list().performScrollToIndex(sections.indexOfHeader(checkNotNull(sections.findFile(path))) + 5)
            assertEquals(HEADER_TOP, top("Feature30.kt"))

            onNode(hasContentDescription("確認済み") and isToggleable() and isInHeaderOf("Feature30.kt")).performClick()

            waitForIdle()
            assertEquals(HEADER_TOP, top("Feature30.kt"))
            onNodeWithText("Feature31.kt", substring = true).assertExists()
        }

    private fun ComposeUiTest.showDiff() =
        setContent {
            OctavoTheme { DiffScreen(state, DisplaySettings(), ::perform, onBack = {}, onOpenInBrowser = {}) }
        }

    private fun ComposeUiTest.list() = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))

    private fun ComposeUiTest.top(text: String) =
        onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top

    private fun ComposeUiTest.isInHeaderOf(text: String): SemanticsMatcher {
        val bounds = onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot
        return SemanticsMatcher("$text と同じ行") { it.boundsInRoot.center.y in bounds.top..bounds.bottom }
    }

    private companion object {
        /** 題名の行と区切り線の下 */
        const val HEADER_TOP = 42f
    }
}
