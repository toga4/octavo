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
import androidx.compose.material3.Text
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
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.label.LabelsLine
import dev.clomie.octavo.core.label.labelPick
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkEditor
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.TalkViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullRoute(
    viewModel: PullViewModel,
    talkViewModel: TalkViewModel,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition?) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val talks by talkViewModel.state.collectAsStateWithLifecycle()
    val refresh = { byUser: Boolean ->
        viewModel.refresh(byUser)
        talkViewModel.refresh(byUser)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh(false) }
    // 会話を解決するとマージできるかが変わり、題名と本文も会話と同じ入力欄で直す。変え終えたら、概要を読み直す
    LaunchedEffect(viewModel, talkViewModel) {
        talkViewModel.state
            .map { it.progress.isChanging }
            .distinctUntilChanged()
            .drop(1)
            .collect { isChanging -> if (!isChanging) viewModel.refresh(byUser = false) }
    }
    val markdownActions =
        remember(viewModel, talkViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { refresh(false) }, markdownRenderers)
        }
    PullScreen(
        state = state,
        talks = talks,
        onRefresh = {
            markdownActions.retry()
            refresh(true)
        },
        onPerform = viewModel::perform,
        onPerformTalk = talkViewModel::perform,
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onOpenReview = onOpenReview,
        onOpenChecks = onOpenChecks,
        onOpenCommits = onOpenCommits,
        onOpenInBrowser = onOpenInBrowser,
        onCopy = onCopy,
        actions = markdownActions,
        modifier = modifier,
    )
}

@Composable
fun PullScreen(
    state: PullUiState,
    talks: TalkUiState,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition?) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val pull = state.pull
    val list = rememberPullListState()
    val writing = rememberWriting(talks.opened, talks.sentTo, onFinish = { onPerformTalk(TalkAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    // 新しい文を書いた会話は、いちばん上に来る
    val onSend = rememberArrival(talks.talks.orEmpty().sumOf { it.posts.size }) { list.showTalks() }
    // 入力欄を広げている間は、概要を隠す。見ていた位置は list に残る
    val showsPull = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsPull) {
            val onEdit = pull?.editableBody?.let { { onPerformTalk(TalkAction.Edit(SourceAction.Open(it))) } }
            TitleBar(state.ref, onBack, onEdit, onOpenInBrowser)
        }
        (state.error ?: talks.progress.error)?.let { ErrorRow(it, onRefresh) }
        if (showsPull) {
            Box(Modifier.weight(1f)) {
                RefreshBox(state.progress.isLoading || talks.progress.isLoading, onRefresh) {
                    PullList(list, pull, talks, writing, onOpenDiff, onPerformTalk, actions, now) {
                        Content(
                            it,
                            state,
                            onPerform,
                            list::showAllTalks,
                            onOpenChecks,
                            onOpenCommits,
                            onCopy,
                            actions,
                            now,
                        )
                    }
                }
                if (pull != null && state.merging.step == Merging.Step.Explaining) {
                    MergeReasons(
                        pull,
                        onClose = { onPerform(MergeAction.Leave) },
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
    Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
        Text(pull.title, style = OctavoTheme.type.title)
        IdentityLine(pull.author, pull.createdAt, now) {
            PullStateBadge(pull, state.progress.isChanging, onChange = { onPerform(PullAction.ChangeState(it)) })
        }
        BranchLine(pull, onCopy)
        ChecksLine(pull, onClick = onOpenChecks)
        HorizontalDivider(color = OctavoTheme.colors.line)
        PeopleLine(
            pull = pull,
            pick = reviewerPick(pull, state.reviewerChoices, onPerform),
            onOpenTalk = onShowTalks,
            onOpenCommits = onOpenCommits,
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        val labelPick =
            labelPick(
                pull.labels,
                state.labelChoices,
                onFind = { onPerform(PullAction.FindLabels) },
                onSet = { label, isOn -> onPerform(PullAction.SetLabel(label, isOn)) },
            ).takeIf { pull.canSetLabels }
        if (pull.labels.isNotEmpty() || labelPick != null) {
            LabelsLine(pull.labels, labelPick)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        MarkdownView(
            pull.body,
            actions,
            Modifier.padding(top = 10.dp, bottom = 14.dp),
            onToggleTask = if (pull.canUpdate) ({ onPerform(PullAction.ToggleTask(it)) }) else null,
        )
        val onSetReaction = { kind: ReactionKind, isOn: Boolean -> onPerform(PullAction.SetReaction(kind, isOn)) }
        ReactionRow(pull.reactions, onSetReaction)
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
