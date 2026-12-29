package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.feature.diff.CommitSamples
import dev.clomie.octavo.feature.diff.CommitScreen
import dev.clomie.octavo.feature.diff.DiffAction
import dev.clomie.octavo.feature.diff.DiffLayers
import dev.clomie.octavo.feature.diff.DiffPanel
import dev.clomie.octavo.feature.diff.DiffPanelState
import dev.clomie.octavo.feature.diff.DiffScreen
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.diff.DiffUiState
import dev.clomie.octavo.feature.diff.PanelContent
import dev.clomie.octavo.feature.diff.rememberDiffPanelState
import dev.clomie.octavo.feature.pull.DiffTab
import dev.clomie.octavo.feature.pull.PullSamples
import dev.clomie.octavo.feature.pull.PullScreen
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullUiState
import dev.clomie.octavo.feature.pull.PullView

/** PR の見出しと、差分とアクティビティのタブ、差分から開くパネルを合わせた画面。[diff] が 1 つのコミットの差分なら、その画面を見せる */
@Composable
internal fun PullDiffStage(
    diff: DiffUiState,
    talks: TalkUiState,
    onPerform: (DiffAction) -> Unit,
    modifier: Modifier = Modifier,
    initialTab: PullTab = PullTab.Diff,
    onPerformTalk: (TalkAction) -> Unit = {},
    onBack: () -> Unit = {},
) {
    val pull = PullSamples.draft
    val panels = rememberDiffPanelState()
    val actions = remember { markdownActions() }
    PullScreen(
        state = PullUiState(pull.ref, pull),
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
        onPerformTalk = onPerformTalk,
        onBack = onBack,
        onOpenRepository = {},
        onOpenChecks = {},
        onOpenRecheck = {},
        onOpenReview = {},
        onOpenArtifact = {},
        onOpenInBrowser = {},
        onShare = {},
        onCopy = {},
        actions = actions,
        modifier = modifier,
        initialView = PullView(initialTab),
        now = TalkSamples.now,
        layers = { content ->
            DiffLayers(
                panels,
                panel = { PanelContent(it, panels, pull.ref, diff, onPerform, onCopy = {}) },
                content = content,
            )
        },
    ) { DiffContent(it, diff, talks, panels, onPerform, onPerformTalk) }
}

@Composable
private fun DiffContent(
    tab: DiffTab,
    diff: DiffUiState,
    talks: TalkUiState,
    panels: DiffPanelState,
    onPerform: (DiffAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
) = if (diff.subject is DiffSubject.Commit) {
    CommitScreen(
        diff,
        onPerform,
        onOpen = {},
        onOpenInBrowser = {},
        onCopy = {},
        onOpenFiles = { panels.open(DiffPanel.Files) },
        tab.frame,
        tab.talkActions,
        now = TalkSamples.now,
        picker = CommitSamples.picker(1),
    )
} else {
    DiffScreen(
        diff,
        talks,
        tab.writing,
        CommitSamples.wholePull,
        tab.frame,
        onPerform,
        onPerformTalk,
        onReloadTalks = {},
        onOpenPanel = panels::open,
        onOpenReview = {},
        onOpenPage = {},
        onOpenInBrowser = {},
        onCopy = {},
        tab.talkActions,
        now = TalkSamples.now,
    )
}
