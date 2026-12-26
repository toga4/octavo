package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.talk.TalkUiState
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTime

/** 大きい差分でも、見えている行だけを作ることを確かめる */
@OptIn(ExperimentalTestApi::class)
class LargeDiffTest {
    @Test
    fun wrap() = scrollsToEnd(LineDisplay.Wrap)

    @Test
    fun scroll() = scrollsToEnd(LineDisplay.Scroll)

    private fun scrollsToEnd(lineDisplay: LineDisplay) =
        runComposeUiTest {
            var state by mutableStateOf(DiffSamples.state(emptyList()))
            val built =
                measureTime {
                    state = DiffSamples.state(DiffSamples.large).copy(display = DisplaySettings(lineDisplay))
                }
            val shown =
                measureTime {
                    setContent {
                        OctavoTheme {
                            DiffScreen(
                                state,
                                TalkUiState(DiffSamples.ref),
                                onPerform = {},
                                onPerformTalk = {},
                                onReloadTalks = {},
                                onBack = {},
                                onOpenReview = {},
                                onOpenRecheck = {},
                                onOpenInBrowser = {},
                                onCopy = {},
                                markdownActions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                            )
                        }
                    }
                    waitForIdle()
                }
            val scrolled =
                measureTime {
                    onNode(hasScrollAction() and hasLazyItems())
                        .performScrollToNode(hasText("Feature233.kt", substring = true))
                }
            val resized =
                measureTime {
                    state = state.copy(display = state.display.withCodeSize(9))
                    waitForIdle()
                }
            println("large $lineDisplay: build $built, show $shown, scroll $scrolled, resize $resized")

            onNodeWithText("Feature233.kt", substring = true).assertExists()
            val nodes = onAllNodes(!isRoot()).fetchSemanticsNodes().size
            assertTrue(nodes < 400, "$nodes 個の要素を作った")
        }

    private fun hasLazyItems() =
        SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)
}
