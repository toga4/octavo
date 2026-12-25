package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.reaction.ReactionButton
import dev.clomie.octavo.core.reaction.ReactionChips
import dev.clomie.octavo.core.reaction.ReactionKind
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
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    bodyActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val pull = state.pull
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        TitleBar(state.ref, onBack, onOpenInBrowser)
        state.error?.let { ErrorRow(it, onRefresh) }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        Box(Modifier.weight(1f)) {
            RefreshBox(state.progress.isLoading, onRefresh) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                ) {
                    pull?.let {
                        Content(
                            it,
                            state.progress.isChanging,
                            onPerform,
                            onOpenTalk,
                            onOpenChecks,
                            onOpenInBrowser,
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
                    onClose = { onPerform(PullAction.LeaveMerge) },
                    onOpenChecks = onOpenChecks,
                    onOpenTalk = onOpenTalk,
                    onShowReviewers = { scope.launch { scroll.animateScrollTo(0) } },
                    onOpenInBrowser = onOpenInBrowser,
                )
            }
        }
        if (pull != null) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            if (state.merging.step == Merging.Step.Confirming) {
                MergeConfirmation(pull, state.merging, state.progress.isChanging, onPerform)
            } else {
                BottomBar(pull, state, onOpenDiff, onOpenReview, onPerform)
            }
        }
    }
}

@Composable
private fun TitleBar(
    ref: PullRequestRef,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Text(
            "${ref.owner}/${ref.repo} #${ref.number}",
            style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        GlyphButton(Glyph.External, "ブラウザで開く", { onOpenInBrowser(ref.url) }, glyphSize = 17.dp)
    }
}

@Composable
private fun Content(
    pull: Pull,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
    onOpenTalk: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    bodyActions: MarkdownActions,
    now: Instant,
) {
    Column {
        Text(pull.title, style = OctavoTheme.type.title)
        IdentityLine(pull, isChanging, onChangeState = { onPerform(PullAction.ChangeState(it)) }, now)
        BranchLine(pull, onCopy)
        ChecksLine(pull, onClick = onOpenChecks)
        HorizontalDivider(color = OctavoTheme.colors.line)
        PeopleLine(
            pull = pull,
            onOpenTalk = onOpenTalk,
            onOpenCommits = { onOpenInBrowser("${pull.ref.url}/commits") },
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (pull.labels.isNotEmpty()) {
            LabelsLine(pull.labels)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        MarkdownView(
            pull.body,
            bodyActions,
            Modifier.padding(top = 10.dp, bottom = 14.dp),
            onToggleTask = if (pull.canUpdate) ({ onPerform(PullAction.ToggleTask(it)) }) else null,
        )
        val onSetReaction = { kind: ReactionKind, isOn: Boolean -> onPerform(PullAction.SetReaction(kind, isOn)) }
        ReactionChips(pull.reactions, onSetReaction) { ReactionButton(pull.reactions, onSetReaction) }
    }
}

@Composable
private fun BottomBar(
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
