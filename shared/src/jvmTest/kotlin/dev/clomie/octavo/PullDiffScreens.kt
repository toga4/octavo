package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.feature.diff.CommitSamples
import dev.clomie.octavo.feature.diff.CommitScreen
import dev.clomie.octavo.feature.diff.DiffSamples
import dev.clomie.octavo.feature.diff.DiffScreen
import dev.clomie.octavo.feature.diff.NoteAction
import dev.clomie.octavo.feature.diff.select
import dev.clomie.octavo.feature.pull.DiffTab
import dev.clomie.octavo.feature.pull.PullSamples
import dev.clomie.octavo.feature.pull.PullScreen
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullUiState
import dev.clomie.octavo.feature.pull.PullView
import kotlin.test.Test

/** PR の見出しと、差分のタブを合わせた画面 */
class PullDiffScreens {
    private val talks = DiffSamples.talks(TalkSamples.inDiff)
    private val actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers())

    @Test
    fun whole() = render("pull-diff") { Diff(it) }

    @Test
    fun light() = render("pull-diff-light", darkTheme = false) { Diff(it) }

    @Test
    fun folded() = render("pull-diff-folded", interact = { swipe(fromY = 700f, toY = 300f) }) { Diff(it) }

    @Test
    fun foldedWithTitle() =
        render(
            "pull-diff-folded-title",
            interact = {
                swipe(fromY = 700f, toY = 300f)
                swipe(fromY = 500f, toY = 580f)
            },
        ) { Diff(it) }

    /** 行を選ぶと、書いている間は、見出しをタブだけにする */
    @Test
    fun noting() = render("pull-diff-note", interact = { press(ROW_X, ROW_Y) }) { Diff(it) }

    @Test
    fun commit() =
        render("pull-diff-commit") { tab ->
            CommitScreen(
                with(CommitSamples) { state().inPull() },
                onPerform = {},
                onOpen = {},
                onOpenInBrowser = {},
                onCopy = {},
                tab.frame,
                actions,
                now = TalkSamples.now,
                picker = CommitSamples.picker(1),
            )
        }

    @Composable
    private fun Diff(tab: DiffTab) {
        var state by remember { mutableStateOf(DiffSamples.state(DiffSamples.files)) }
        DiffScreen(
            state,
            talks,
            tab.writing,
            CommitSamples.wholePull,
            tab.frame,
            onPerform = { if (it is NoteAction.SelectLine) state = state.select(it.path, it.row) },
            onPerformTalk = {},
            onReloadTalks = {},
            onOpenReview = {},
            onOpenInBrowser = {},
            onCopy = {},
            actions,
            now = TalkSamples.now,
        )
    }

    private fun render(
        name: String,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
        diff: @Composable (DiffTab) -> Unit,
    ) = renderScreen(name, darkTheme, interact) {
        PullScreen(
            state = PullUiState(PullSamples.draft.ref, PullSamples.draft),
            talks = talks,
            timeline = TimelineUiState(emptyList()),
            timelineActions = TimelineActions(onRetry = {}, onArrange = {}, onOpenItem = {}, onOpenCode = {}),
            onRefresh = {},
            onPerform = {},
            onPerformTalk = {},
            onBack = {},
            onOpenRepository = {},
            onOpenReview = {},
            onOpenChecks = {},
            onOpenRecheck = {},
            onOpenInBrowser = {},
            onShare = {},
            onCopy = {},
            actions = actions,
            initialView = PullView(PullTab.Diff),
            now = TalkSamples.now,
            diff = diff,
        )
    }

    private companion object {
        /** 選ぶ行の位置 */
        const val ROW_X = 250f
        const val ROW_Y = 653f
    }
}
