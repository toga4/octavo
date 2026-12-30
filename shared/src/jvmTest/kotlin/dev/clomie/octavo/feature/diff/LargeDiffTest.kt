package dev.clomie.octavo.feature.diff

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import kotlin.test.Test
import kotlin.test.assertTrue

/** 大きい差分でも、見えている行だけを作ることを確かめる */
@OptIn(ExperimentalTestApi::class)
class LargeDiffTest {
    @Test
    fun wrap() = scrollsToEnd(LineDisplay.Wrap)

    @Test
    fun scroll() = scrollsToEnd(LineDisplay.Scroll)

    private fun scrollsToEnd(lineDisplay: LineDisplay) =
        runComposeUiTest {
            val state = DiffSamples.state(DiffSamples.large).copy(display = DisplaySettings(lineDisplay))
            setContent {
                OctavoTheme {
                    DiffStage(state, DiffSamples.talks(), onPerform = {})
                }
            }
            val last = hasText("Feature60.kt", substring = true)

            onNode(hasScrollAction() and hasLazyItems()).performScrollToNode(last)

            onNode(last).assertExists()
            val nodes = onAllNodes(!isRoot()).fetchSemanticsNodes().size
            assertTrue(nodes < 400, "$nodes 個の要素を作った")
        }

    private fun hasLazyItems() =
        SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)
}
