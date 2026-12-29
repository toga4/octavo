package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.design.CollapsingHeaderState
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.rememberCollapsingHeaderState
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkEditor
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.TimelineViewModel
import kotlin.time.Clock
import kotlin.time.Instant

/** 差分のタブから開いたパネルなど、見出しごと覆う画面を、PR の画面 (content) に重ねる */
typealias PullLayers = @Composable (content: @Composable () -> Unit) -> Unit

private val NoLayers: PullLayers = { it() }

@Composable
fun PullRoute(
    viewModel: PullViewModel,
    talkViewModel: TalkViewModel,
    timelineViewModel: TimelineViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenItem: (ItemRef) -> Unit,
    onOpenLabel: (Label) -> Unit,
    onOpenCode: (RelatedCode) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** 初めに見せるタブ */
    initialView: PullView = PullView(),
    /** 開いた後に、リンクから移るタブ。移ったら [onShowView] を呼ぶ */
    requestedView: PullView? = null,
    onShowView: () -> Unit = {},
    anchor: AnchorState = rememberAnchorState(initialView.anchor),
    layers: PullLayers = NoLayers,
    diff: @Composable (DiffTab) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val talks by talkViewModel.state.collectAsStateWithLifecycle()
    val timeline by timelineViewModel.state.collectAsStateWithLifecycle()
    val refresh = { byUser: Boolean ->
        viewModel.refresh(byUser)
        talkViewModel.refresh(byUser)
        timelineViewModel.refresh(byUser)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh(false) }
    // 会話を解決するとマージできるかが変わり、題名と本文も会話と同じ入力欄で直す
    LaunchedEffect(viewModel, talks.changeCount) {
        if (talks.changeCount > 0) viewModel.perform(PullAction.TalksChanged)
    }
    // ラベルやレビュアーのほか、会話と同じ入力欄で直す題名も、変えると出来事になる
    LaunchedEffect(timelineViewModel, state.changeCount, talks.changeCount) {
        if (state.changeCount + talks.changeCount > 0) timelineViewModel.reload()
    }
    val currentOnOpenItem by rememberUpdatedState(onOpenItem)
    LaunchedEffect(viewModel, state.revert) {
        state.revert?.let {
            viewModel.perform(RevertAction.Opened)
            currentOnOpenItem(it)
        }
    }
    val markdownActions =
        remember(viewModel, talkViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { refresh(false) }, markdownRenderers)
        }
    PullScreen(
        state = state,
        talks = talks,
        timeline = timeline,
        timelineActions =
            TimelineActions({ refresh(true) }, timelineViewModel::arrange, onOpenItem, onOpenLabel, onOpenCode),
        onRefresh = {
            markdownActions.retry()
            refresh(true)
        },
        onPerform = viewModel::perform,
        onPerformTalk = talkViewModel::perform,
        onBack = onBack,
        onOpenRepository = onOpenRepository,
        onOpenChecks = onOpenChecks,
        onOpenRecheck = onOpenRecheck,
        onOpenReview = onOpenReview,
        onOpenArtifact = onOpenArtifact,
        onOpenInBrowser = onOpenInBrowser,
        onShare = onShare,
        onCopy = onCopy,
        actions = markdownActions,
        modifier = modifier,
        initialView = initialView,
        requestedView = requestedView,
        onShowView = onShowView,
        anchor = anchor,
        layers = layers,
        diff = diff,
    )
}

/** PR の見出しと、概要・差分・アクティビティのタブ。差分のタブの中身は [diff] で描く */
@Composable
fun PullScreen(
    state: PullUiState,
    talks: TalkUiState,
    timeline: TimelineUiState,
    timelineActions: TimelineActions,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialView: PullView = PullView(),
    requestedView: PullView? = null,
    onShowView: () -> Unit = {},
    anchor: AnchorState = rememberAnchorState(initialView.anchor),
    now: Instant = Clock.System.now(),
    layers: PullLayers = NoLayers,
    diff: @Composable (DiffTab) -> Unit,
) {
    val view = rememberPullViewState(initialView, requestedView, anchor, onShowView)
    val header = rememberCollapsingHeaderState()
    val activity = rememberPullActivityState()
    val writing = rememberWriting(talks.opened, talks.sentTo, onFinish = { onPerformTalk(TalkAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onSend = activity.rememberSending(talks, timeline.order, writing)
    layers {
        val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Column(modifier.fillMaxSize().windowInsetsPadding(insets)) {
            // 入力欄を広げている間は、ほかを隠す。見ていた位置は、view と activity に残る
            if (editorSize?.isExpanded == true) {
                PullError(state, talks, onRefresh)
            } else {
                val progress = refreshing(state, talks, timeline)
                PullRefreshBox(view.tabs.target, state.isHeadingKnown, progress, onRefresh, Modifier.weight(1f)) {
                    PullHeader(
                        header,
                        state,
                        view.tabs,
                        talks.unresolved?.size,
                        find = { view.finds.current },
                        shape = { view.shapeWith(writing) },
                        onBack = if (view.canGoBack) view::goBack else onBack,
                        onEdit = { onPerformTalk(TalkAction.Edit(SourceAction.Open(it))) },
                        onOpenRepository,
                        onOpenRecheck,
                        onOpenReview,
                        onShare,
                        onCopy,
                        onPerform,
                        now,
                    ) {
                        PullPages(
                            view,
                            header,
                            activity,
                            writing,
                            state,
                            talks,
                            timeline,
                            timelineActions,
                            onRefresh,
                            onPerform,
                            onPerformTalk,
                            onOpenChecks,
                            onOpenArtifact,
                            onOpenInBrowser,
                            actions,
                            now,
                            diff,
                        )
                    }
                }
            }
            if (editorSize != null) TalkEditor(talks, writing, editorSize, onSend, onPerformTalk, actions)
        }
    }
}

/** 上に印を見せる進行。初めて読んでいる間の印は、題名に重ならないように、中身の所に出すため除く */
private fun refreshing(
    state: PullUiState,
    talks: TalkUiState,
    timeline: TimelineUiState,
): List<Progress> =
    listOfNotNull(
        state.progress.takeUnless { state.showsOnlyTitle },
        talks.progress.takeIf { talks.talks != null },
        timeline.progress.takeIf { timeline.activities != null },
    )

/**
 * 差分のタブでは読み直さない。読み直すと、読んでいる位置と開いた行が消える。
 *
 * 差分を読んでいる間の印は、差分の中に出る。[isHeadingKnown] が false の間は差分を見せないため、ここで見せる。
 */
@Composable
private fun PullRefreshBox(
    tab: PullTab,
    isHeadingKnown: Boolean,
    progress: List<Progress>,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isEnabled = tab != PullTab.Diff
    val showsProgress = isEnabled || !isHeadingKnown
    RefreshBox(showsProgress && progress.any { it.isLoading }, onRefresh, modifier, isEnabled) { content() }
}

/** タブの中身。左右のスライドでも切り替わる */
@Composable
private fun PullPages(
    view: PullViewState,
    header: CollapsingHeaderState,
    activity: PullActivityState,
    writing: Writing,
    state: PullUiState,
    talks: TalkUiState,
    timeline: TimelineUiState,
    timelineActions: TimelineActions,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    diff: @Composable (DiffTab) -> Unit,
) {
    // 行へのコメントの欄は、差分と一緒に動く。書いている間は、コードを横に送る指で、欄が画面の外へ出ないようにする
    val isNoting = writing.to == null && view.shapeWith(writing) in setOf(HeaderShape.Tabs, HeaderShape.Hidden)
    TabPager(view.tabs, isSwipeable = !isNoting) { tab ->
        when (tab) {
            PullTab.Overview -> {
                Column {
                    PullError(state, talks, onRefresh)
                    if (state.showsOnlyTitle && state.progress.isLoading) LoadingRow()
                    PullOverview(
                        state,
                        isWriting = writing.to != null,
                        onPerform,
                        onOpenChecks,
                        onOpenTalk = {
                            activity.show(TalkFilter.Unresolved)
                            view.moveTo(PullView(PullTab.Activity))
                        },
                        timelineActions.onOpenItem,
                        onOpenArtifact,
                        timelineActions.onOpenLabel,
                        onOpenInBrowser,
                        holdFind = { view.finds.Hold(PullTab.Overview, it) },
                        actions,
                    )
                }
            }

            PullTab.Activity -> {
                Column {
                    PullError(state, talks, onRefresh)
                    if (state.showsOnlyTitle && state.progress.isLoading) LoadingRow()
                    if (state.pull != null) {
                        PullActivity(
                            activity,
                            state.pull.ref,
                            talks,
                            timeline,
                            timelineActions,
                            view.anchor,
                            // 指で送ったときと同じ形にして、見せる場所を広く取る
                            onFindAnchor = header::foldHeading,
                            writing,
                            onOpenDiff = { view.moveTo(PullView(PullTab.Diff, it)) },
                            onPerformTalk,
                            holdFind = { view.finds.Hold(PullTab.Activity, it) },
                            actions,
                            now,
                        )
                    }
                }
            }

            PullTab.Diff -> {
                diff(view.diffTab(state.pull?.base, header, writing, actions))
            }
        }
    }
}

@Composable
private fun PullError(
    state: PullUiState,
    talks: TalkUiState,
    onRefresh: () -> Unit,
) {
    (state.error ?: talks.progress.error)?.let { ErrorRow(it, onRefresh) }
}
