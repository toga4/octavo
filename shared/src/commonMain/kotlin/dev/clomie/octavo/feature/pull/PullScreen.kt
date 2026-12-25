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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.label.LabelsLine
import dev.clomie.octavo.core.label.labelPick
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullRoute(
    viewModel: PullViewModel,
    onBack: () -> Unit,
    onOpenDiff: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenTalk: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val bodyActions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    PullScreen(
        state = state,
        onRefresh = {
            bodyActions.retry()
            viewModel.refresh(byUser = true)
        },
        onPerform = viewModel::perform,
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onOpenReview = onOpenReview,
        onOpenTalk = onOpenTalk,
        onOpenChecks = onOpenChecks,
        onOpenCommits = onOpenCommits,
        onOpenInBrowser = onOpenInBrowser,
        onCopy = onCopy,
        bodyActions = bodyActions,
        modifier = modifier,
    )
}

@Composable
fun PullScreen(
    state: PullUiState,
    onRefresh: () -> Unit,
    onPerform: (PullAction) -> Unit,
    onBack: () -> Unit,
    onOpenDiff: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenTalk: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    bodyActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val pull = state.pull
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(PullAction.DraftCleared) })
    val to = writing.to
    val editorSize = writing.rememberSize()
    // 入力欄を広げている間は、概要を隠す。見ていた位置は scroll に残る
    val showsPull = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsPull) {
            val onEdit = pull?.editableBody?.let { { onPerform(PullAction.Edit(SourceAction.Open(it))) } }
            TitleBar(state.ref, onBack, onEdit, onOpenInBrowser)
        }
        state.error?.let { ErrorRow(it, onRefresh) }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        if (showsPull) {
            Box(Modifier.weight(1f)) {
                RefreshBox(state.progress.isLoading, onRefresh) {
                    // まだ読めていなくても、引いて読み直せるように、送れる範囲を置く
                    Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        pull?.let {
                            Content(
                                it,
                                state,
                                onPerform,
                                onOpenTalk,
                                onOpenChecks,
                                onOpenCommits,
                                onCopy,
                                bodyActions,
                                now,
                            )
                        }
                    }
                }
                if (pull != null && state.merging.step == Merging.Step.Explaining) {
                    MergeReasons(
                        pull,
                        onClose = { onPerform(MergeAction.Leave) },
                        onOpenChecks = onOpenChecks,
                        onOpenTalk = onOpenTalk,
                        onShowReviewers = { scope.launch { scroll.animateScrollTo(0) } },
                        onOpenInBrowser = onOpenInBrowser,
                    )
                }
            }
        }
        if (to is Recipient.Source && editorSize != null) {
            writing.Draft(to) { BodyEditor(to.body, state, writing, editorSize, onPerform) }
        } else if (pull != null) {
            BottomBar(pull, state, onOpenDiff, onOpenReview, onPerform)
        }
    }
}

/** 題名と本文を直す入力欄 */
@Composable
private fun BodyEditor(
    body: EditableBody,
    state: PullUiState,
    writing: Writing,
    size: EditorSize,
    onPerform: (PullAction) -> Unit,
) = SourceEditor(
    body = body,
    opened = state.opened,
    writing = writing,
    size = size,
    canSave = !state.progress.isChanging,
    onPerform = { onPerform(PullAction.Edit(it)) },
    people = state.people,
    onFindPeople = { onPerform(PullAction.FindPeople(it)) },
)

@Composable
private fun Content(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    onOpenTalk: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenCommits: () -> Unit,
    onCopy: (String) -> Unit,
    bodyActions: MarkdownActions,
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
            onOpenTalk = onOpenTalk,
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
            bodyActions,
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
