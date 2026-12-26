package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionRow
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
    onOpenDiff: (DiffPosition?) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenItem: (ItemRef) -> Unit,
    onOpenCode: (RelatedCode) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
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
        onOpenDiff = onOpenDiff,
        onOpenReview = onOpenReview,
        onOpenChecks = onOpenChecks,
        onOpenCommits = onOpenCommits,
        onOpenInBrowser = onOpenInBrowser,
        onShare = onShare,
        onCopy = onCopy,
        actions = markdownActions,
        modifier = modifier,
    )
}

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
    onOpenDiff: (DiffPosition?) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val pull = state.pull
    val list = rememberPullListState()
    val writing = rememberWriting(talks.opened, talks.sentTo, onFinish = { onPerformTalk(TalkAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onSend = list.rememberSending(talks, timeline.order, writing)
    // 入力欄を広げている間は、概要を隠す。見ていた位置は list に残る
    val showsPull = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsPull) {
            val onEdit = pull?.editableBody?.let { { onPerformTalk(TalkAction.Edit(SourceAction.Open(it))) } }
            TitleBar(state.ref, pull?.title, onBack, onEdit, onOpenRepository, onShare)
        }
        (state.error ?: talks.progress.error)?.let { ErrorRow(it, onRefresh) }
        if (showsPull) {
            Box(Modifier.weight(1f)) {
                val isLoading = listOf(state.progress, talks.progress, timeline.progress).any { it.isLoading }
                RefreshBox(isLoading, onRefresh) {
                    val top: @Composable (Pull) -> Unit = {
                        val onShowTalks = list::showComments
                        Content(it, state, onPerform, onShowTalks, onOpenChecks, onOpenCommits, onCopy, actions, now)
                    }
                    PullList(
                        list,
                        pull,
                        talks,
                        timeline,
                        timelineActions,
                        writing,
                        onOpenDiff,
                        onPerformTalk,
                        actions,
                        now,
                        top,
                    )
                }
                if (pull != null && state.merging.step == Merging.Step.Explaining) {
                    MergeReasons(
                        pull,
                        state.merging,
                        onPerform,
                        onOpenChecks = onOpenChecks,
                        onOpenTalk = list::showUnresolvedTalks,
                        onShowReviewers = list::showTop,
                        onOpenInBrowser = onOpenInBrowser,
                    )
                }
            }
        }
        if (editorSize != null) {
            TalkEditor(talks, writing, editorSize, onSend, onPerformTalk, actions)
        } else if (pull != null) {
            BottomBar(pull, state, onOpenDiff = { onOpenDiff(null) }, onOpenReview, onPerform)
        }
    }
}

@Composable
private fun Content(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    onShowTalks: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            Text(pull.title, style = OctavoTheme.type.title)
            IdentityLine(pull.author, pull.createdAt, now) {
                PullStateBadge(
                    pull,
                    state.progress.isChanging,
                    onChange = { onPerform(PullAction.ChangeState(it)) },
                )
            }
            BranchLine(pull, onCopy)
        }
        PullFacts(pull, state, onPerform, onShowTalks, onOpenChecks, onOpenCommits)
        Column(Modifier.padding(horizontal = 14.dp)) {
            MarkdownView(
                pull.body,
                actions,
                Modifier.padding(top = 10.dp, bottom = 14.dp),
                onToggleTask = if (pull.canUpdate) ({ onPerform(PullAction.ToggleTask(it)) }) else null,
            )
            ReactionRow(
                pull.reactions,
                onSet = { kind, isOn -> onPerform(PullAction.SetReaction(kind, isOn)) },
            )
        }
    }
}

/** 画面の下のボタンか、マージを確かめる表示 */
@Composable
private fun BottomBar(
    pull: Pull,
    state: PullUiState,
    onOpenDiff: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.merging.step == Merging.Step.Confirming) {
            MergeConfirmation(pull, state.merging, state.progress.isChanging, onPerform)
        } else {
            Buttons(pull, state, onOpenDiff, onOpenReview, onPerform)
        }
    }
}

@Composable
private fun Buttons(
    pull: Pull,
    state: PullUiState,
    onOpenDiff: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    val isChanging = state.progress.isChanging
    val next =
        when (pull.state) {
            PullState.Draft -> PullChange.Ready
            PullState.Closed -> PullChange.Reopen
            PullState.Open, PullState.Merged -> null
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (next != null && pull.canUpdate) {
            OutlinedPillButton(onClick = { onPerform(PullAction.ChangeState(next)) }, enabled = !isChanging) {
                // ほかの人の PR では、レビューのボタンに場所を譲る
                GlyphIcon(next.glyph, if (pull.isMine) null else next.label, strokeWidth = 2.2f)
                if (pull.isMine) Text(next.label)
            }
        }
        pull.merge?.let { MergeButton(pull, it, state.merging, enabled = !isChanging, onPerform) }
        if (!pull.isMine) ReviewButton(state.noteCount, onClick = { onOpenReview(pull.headCommit) })
        PillButton(onClick = onOpenDiff, modifier = Modifier.weight(1f)) {
            Text("差分")
        }
    }
}
