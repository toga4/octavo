package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.HeaderFrame
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.rememberCollapsingHeaderState
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.CommentField
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkEditor
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.TimelineViewModel
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullRoute(
    viewModel: PullViewModel,
    talkViewModel: TalkViewModel,
    timelineViewModel: TimelineViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenItem: (ItemRef) -> Unit,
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
    val markdownActions =
        remember(viewModel, talkViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { refresh(false) }, markdownRenderers)
        }
    PullScreen(
        state = state,
        talks = talks,
        timeline = timeline,
        timelineActions =
            TimelineActions(onRetry = { refresh(true) }, timelineViewModel::arrange, onOpenItem, onOpenCode),
        onRefresh = {
            markdownActions.retry()
            refresh(true)
        },
        onPerform = viewModel::perform,
        onPerformTalk = talkViewModel::perform,
        onBack = onBack,
        onOpenRepository = onOpenRepository,
        onOpenReview = onOpenReview,
        onOpenChecks = onOpenChecks,
        onOpenRecheck = onOpenRecheck,
        onOpenInBrowser = onOpenInBrowser,
        onShare = onShare,
        onCopy = onCopy,
        actions = markdownActions,
        modifier = modifier,
        initialView = initialView,
        requestedView = requestedView,
        onShowView = onShowView,
        diff = diff,
    )
}

/** PR の見出しと、概要・アクティビティ・差分のタブ。差分のタブの中身は [diff] で描く */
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
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialView: PullView = PullView(),
    requestedView: PullView? = null,
    onShowView: () -> Unit = {},
    now: Instant = Clock.System.now(),
    diff: @Composable (DiffTab) -> Unit,
) {
    val tabs = rememberPullViewState(initialView, requestedView, onShowView)
    val tab = tabs.view.tab
    val header = rememberCollapsingHeaderState()
    // タブを替えて戻したときに、見ていた位置を保つ
    val scroll = rememberScrollState()
    val activity = rememberPullActivityState()
    val diffState = rememberSaveableStateHolder()
    val writing = rememberWriting(talks.opened, talks.sentTo, onFinish = { onPerformTalk(TalkAction.DraftCleared) })
    val frame: HeaderFrame = { isWriting, content ->
        PullHeader(
            header,
            state,
            tab,
            talks.unresolved?.size,
            isWriting,
            onBack = if (tabs.canGoBack) tabs::goBack else onBack,
            onEdit = state.pull?.editableBody?.let { { onPerformTalk(TalkAction.Edit(SourceAction.Open(it))) } },
            onOpenRepository,
            onOpenRecheck,
            onShare,
            onCopy,
            onSelect = tabs::select,
            onPerform,
            now,
            content,
        )
    }
    if (tab == PullTab.Diff) {
        val place = tabs.view.place
        val onShowPlace = {
            // 指で送ったときと同じ形にして、見せる場所を広く取る
            if (place?.position != null) header.foldHeading()
            tabs.placeShown()
        }
        diffState.SaveableStateProvider(PullTab.Diff) {
            Box(modifier) { diff(DiffTab(frame, place, onShowPlace, writing)) }
        }
    } else {
        PullPage(
            tab,
            state,
            talks,
            timeline,
            timelineActions,
            writing,
            scroll,
            activity,
            frame,
            onMove = tabs::moveTo,
            onRefresh,
            onPerform,
            onPerformTalk,
            onOpenReview,
            onOpenChecks,
            onOpenInBrowser,
            actions,
            now,
            modifier,
        )
    }
}

/** 概要かアクティビティのタブと、その下のボタンか入力欄 */
@Composable
private fun PullPage(
    tab: PullTab,
    state: PullUiState,
    talks: TalkUiState,
    timeline: TimelineUiState,
    timelineActions: TimelineActions,
    writing: Writing,
    scroll: ScrollState,
    activity: PullActivityState,
    frame: HeaderFrame,
    /** 別のタブへ移る */
    onMove: (PullView) -> Unit,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val pull = state.pull
    val editorSize = writing.rememberSize()
    val onSend = activity.rememberSending(talks, timeline.order, writing)
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        val error: @Composable () -> Unit = {
            (state.error ?: talks.progress.error)?.let { ErrorRow(it, onRefresh) }
        }
        // 入力欄を広げている間は、ほかを隠す。見ていた位置は、scroll と activity に残る
        if (editorSize?.isExpanded != true) {
            val isLoading = listOf(state.progress, talks.progress, timeline.progress).any { it.isLoading }
            RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
                frame(editorSize != null) {
                    Column {
                        error()
                        if (tab == PullTab.Overview) {
                            val onOpenTalk = {
                                activity.show(TalkFilter.Unresolved)
                                onMove(PullView(PullTab.Activity))
                            }
                            PullOverview(state, scroll, onPerform, onOpenChecks, onOpenTalk, onOpenInBrowser, actions)
                        } else if (pull != null) {
                            PullActivity(
                                activity,
                                pull.ref,
                                talks,
                                timeline,
                                timelineActions,
                                writing,
                                onOpenDiff = { onMove(PullView(PullTab.Diff, it)) },
                                onPerformTalk,
                                actions,
                                now,
                            )
                        }
                    }
                }
            }
        } else {
            error()
        }
        when {
            editorSize != null -> {
                TalkEditor(talks, writing, editorSize, onSend, onPerformTalk, actions)
            }

            pull == null -> {}

            tab == PullTab.Overview -> {
                PullButtons(pull, state, onOpenReview, onPerform)
            }

            else -> {
                CommentField(onClick = { writing.start(Recipient.Whole) })
            }
        }
    }
}
