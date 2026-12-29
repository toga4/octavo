package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.markdownActions
import kotlin.test.Test
import kotlin.test.assertEquals

/** PR を開いてから読み終えるまでに、見えているものの位置が動かないこと */
@OptIn(ExperimentalTestApi::class)
class PullOpeningTest {
    private val pull = PullSamples.draft.copy(title = TITLE, body = readMarkdown("Description"), changedFiles = 12)
    private val ref = pull.ref
    private var state by mutableStateOf(PullUiState(ref))
    private var talks by mutableStateOf(TalkUiState(ref))

    /** 一覧から開いたときは、題名とタブを初めから見せる。題名が 2 行になっても、読み終えたときに動かない */
    @Test
    fun keepsTabsWhenTitleIsKnown() =
        runComposeUiTest {
            state = PullUiState(ref, knownTitle = TITLE)
            showPull()
            onNodeWithText(TITLE).assertIsDisplayed()
            val before = tabs()

            state = state.copy(pull = pull)
            onNodeWithText("Description").assertIsDisplayed()
            assertEquals(before, tabs())

            talks = TalkUiState(ref, TalkSamples.talks)
            assertEquals(before, tabs())
        }

    /** URL から開いたときなど、題名が分からない間は、タブを見せない */
    @Test
    fun hidesTabsUntilTitleIsKnown() =
        runComposeUiTest {
            showPull()
            onNodeWithText("Overview").assertIsNotDisplayed()

            state = state.copy(pull = pull)
            onNodeWithText("Overview").assertIsDisplayed()
        }

    /** 差分のリンクから開いたときも、題名が分かるまで、読み込みの印を見せる */
    @Test
    fun showsProgressOnEveryTab() {
        for (tab in PullTab.entries) {
            runComposeUiTest {
                state = PullUiState(ref, progress = Progress(isLoading = true))
                showPull(PullView(tab))

                onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
            }
        }
    }

    /** 読めなければ、理由を見せる */
    @Test
    fun showsErrorWithoutTitle() =
        runComposeUiTest {
            state = PullUiState(ref, progress = Progress(error = "読めない"))
            showPull()

            onNodeWithText("読めない").assertIsDisplayed()
            onNodeWithText("Overview").assertIsDisplayed()
        }

    /** 場所を空けるための見本を見せない。読み上げの対象にならないことは、`HiddenContentTest` が確かめる */
    @Test
    fun hidesSamples() =
        runComposeUiTest {
            state = PullUiState(ref, knownTitle = TITLE)
            showPull()

            onNodeWithText("Open").assertIsNotDisplayed()
            onNodeWithText("main").assertIsNotDisplayed()
        }

    /** 各タブの、左上の位置 */
    private fun ComposeUiTest.tabs() =
        PullTab.entries.map { it.label }.map { name ->
            val bounds = onNodeWithText(name, substring = true).getUnclippedBoundsInRoot()
            bounds.left to bounds.top
        }

    private fun ComposeUiTest.showPull(view: PullView = PullView()) =
        setContent {
            OctavoTheme {
                PullScreen(
                    state = state,
                    talks = talks,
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
                    actions = remember { markdownActions() },
                    modifier = Modifier.size(412.dp, 915.dp).background(OctavoTheme.colors.background),
                    initialView = view,
                    now = pull.createdAt,
                ) { tab -> tab.frame(HeaderShape.Whole, null) {} }
            }
        }

    private companion object {
        const val TITLE = "差分の行を折り返すか横に送るかを、画面の上のボタンで選べるようにして、選んだ見せ方を端末に残す"
    }
}
