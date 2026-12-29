package dev.clomie.octavo.feature.pull

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.rememberFindControl
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.markdownActions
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

    /** 概要では本文の中を探し、押し間違えないように、マージなどのボタンを隠す */
    @Test
    fun findsInDescription() =
        runComposeUiTest {
            val body = "<p>前の文</p>".repeat(60) + "<p>終わりの文</p>"
            show(PullTab.Overview, PullSamples.draft.copy(body = readMarkdown(body)))
            onNodeWithText("Ready for review").assertIsDisplayed()

            find("Find in description", "終わりの文")

            onNode(hasText("終わりの文") and hasSetTextAction().not()).assertIsDisplayed()
            onNodeWithText("1/1").assertIsDisplayed()
            onNodeWithText("Ready for review").assertDoesNotExist()

            onNodeWithText("Activity").performClick()
            waitForIdle()
            onNodeWithText("Overview").performClick()
            waitForIdle()
            onNodeWithText("Ready for review").assertIsDisplayed()
        }

    /** 会話の中を探し、解決して畳んだ会話は、そこへ移るときに開く */
    @Test
    fun findsInFoldedTalk() =
        runComposeUiTest {
            val folded = TalkSamples.talks.first { it.isResolved && it.place != null }
            val post = folded.posts.first().copy(body = readMarkdown("<p>始まりの文</p><p>畳んだ中の文</p>"))
            show(PullTab.Activity, talks = TalkSamples.talks - folded + folded.copy(posts = listOf(post)))
            onNodeWithText("畳んだ中の文").assertDoesNotExist()

            find("Find in conversations", "畳んだ中の文")

            onNode(hasText("畳んだ中の文") and hasSetTextAction().not()).assertIsDisplayed()
            onNodeWithText("Add a comment").assertDoesNotExist()
        }

    private fun ComposeUiTest.find(
        button: String,
        word: String,
    ) {
        onNodeWithContentDescription(button).performClick()
        waitForIdle()
        onNode(hasSetTextAction()).performTextInput(word)
        waitForIdle()
    }

    private fun perform(action: FindAction) {
        finding =
            when (action) {
                is FindAction.Search -> finding.copy(word = action.word)
                is FindAction.Move -> finding.move(action.distance)
                FindAction.Close -> Finding()
            }
    }

    private fun ComposeUiTest.show(
        tab: PullTab = PullTab.Diff,
        pull: Pull = PullSamples.draft,
        talks: List<Talk> = emptyList(),
    ) = setContent {
        OctavoTheme {
            PullScreen(
                state = PullUiState(pull.ref, pull),
                talks = TalkUiState(pull.ref, talks),
                timeline = TimelineUiState(emptyList()),
                timelineActions =
                    TimelineActions(
                        onRetry = {},
                        onArrange = {},
                        onOpenItem = {},
                        onOpenLabel = {},
                        onOpenCode = {},
                    ),
                onRefresh = {},
                onPerform = {},
                onPerformTalk = {},
                onBack = {},
                onOpenRepository = {},
                onOpenChecks = {},
                onOpenRecheck = {},
                onOpenReview = {},
                onOpenArtifact = {},
                onOpenInBrowser = {},
                onShare = {},
                onCopy = {},
                actions =
                    remember {
                        markdownActions()
                    },
                initialView = PullView(tab),
            ) {
                it.frame(HeaderShape.Whole, rememberFindControl(finding, "Find in diff", onFind = ::perform)) {}
            }
        }
    }
}
