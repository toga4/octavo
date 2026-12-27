package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.rememberFindControl
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import kotlin.test.Test
import kotlin.test.assertFalse

/** PR の見出しから、見ているタブの中を探す */
@OptIn(ExperimentalTestApi::class)
class PullFindTest {
    private var finding by mutableStateOf(Finding<Int>())

    /** 探している間は、題名を隠し、検索欄とタブを残す */
    @Test
    fun replacesBarWhileFinding() =
        runComposeUiTest {
            show()
            onNodeWithText(PullSamples.draft.title).assertIsDisplayed()
            onNodeWithContentDescription("Find in diff").performClick()
            waitForIdle()

            onNodeWithContentDescription("Share").assertDoesNotExist()
            onNodeWithText(PullSamples.draft.title).assertIsNotDisplayed()
            onNodeWithText("Files changed", substring = true).assertIsDisplayed()

            onNodeWithContentDescription("Close search").performClick()
            waitForIdle()
            onNodeWithText(PullSamples.draft.title).assertIsDisplayed()
        }

    /** 別のタブへ移ると、検索を閉じる */
    @Test
    fun closesWhenLeavingTab() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("Find in diff").performClick()
            waitForIdle()

            onNodeWithText("Overview").performClick()
            waitForIdle()

            assertFalse(finding.isOpen)
            onNodeWithContentDescription("Share").assertIsDisplayed()
            onNodeWithContentDescription("Find in diff").assertDoesNotExist()
        }

    private fun perform(action: FindAction) {
        finding =
            when (action) {
                is FindAction.Search -> finding.copy(word = action.word)
                is FindAction.Move -> finding.move(action.distance)
                FindAction.Close -> Finding()
            }
    }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                PullScreen(
                    state = PullUiState(PullSamples.draft.ref, PullSamples.draft),
                    talks = TalkUiState(PullSamples.draft.ref, emptyList()),
                    timeline = TimelineUiState(emptyList()),
                    timelineActions = TimelineActions(onRetry = {}, onArrange = {}, onOpenItem = {}, onOpenCode = {}),
                    onRefresh = {},
                    onPerform = {},
                    onPerformTalk = {},
                    onBack = {},
                    onOpenRepository = {},
                    onOpenChecks = {},
                    onOpenRecheck = {},
                    onOpenInBrowser = {},
                    onShare = {},
                    onCopy = {},
                    actions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
                    initialView = PullView(PullTab.Diff),
                ) { tab ->
                    tab.frame(HeaderShape.Whole, rememberFindControl(finding, "Find in diff", onFind = ::perform)) {}
                }
            }
        }
}
