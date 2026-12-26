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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlinx.coroutines.launch

/** 概要のタブ。CI の結果・レビュアー・ラベルと、本文。その下に、マージなどのボタンを置く */
@Composable
internal fun PullOverview(
    state: PullUiState,
    /** 会話への入力欄を開いている。ボタンを隠して、場所を譲る */
    isWriting: Boolean,
    onPerform: (PullAction) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
) = Column(Modifier.fillMaxSize()) {
    val pull = state.pull ?: return@Column
    Description(pull, state, onPerform, onOpenChecks, onOpenTalk, onOpenInBrowser, actions, Modifier.weight(1f))
    if (!isWriting) PullButtons(pull, state, onOpenReview, onPerform)
}

/** 本文まで。マージできない理由は、その上に重ねる */
@Composable
private fun Description(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    // 理由の吹き出しの影が、下のボタンを暗くしないように切る
    Box(modifier.fillMaxSize().clipToBounds()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 6.dp, bottom = 12.dp)) {
            PullFacts(pull, state, onPerform, onOpenChecks)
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
        if (state.merging.step == Merging.Step.Explaining) {
            val scope = rememberCoroutineScope()
            MergeReasons(
                pull,
                state.merging,
                onPerform,
                onOpenChecks,
                onOpenTalk,
                onShowReviewers = { scope.launch { scroll.animateScrollTo(0) } },
                onOpenInBrowser,
            )
        }
    }
}

/** 概要の下のボタンか、マージを確かめる表示。できることが無ければ、何も置かない */
@Composable
private fun PullButtons(
    pull: Pull,
    state: PullUiState,
    onOpenReview: (commit: String) -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    if (pull.nextChange == null && pull.merge == null && pull.isMine) return
    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.merging.step == Merging.Step.Confirming) {
            MergeConfirmation(pull, state.merging, state.progress.isChanging, onPerform)
        } else {
            Buttons(pull, state, onOpenReview, onPerform)
        }
    }
}

/** 下のボタンで変えられる状態。無ければ null */
private val Pull.nextChange: PullChange?
    get() =
        when (state) {
            PullState.Draft -> PullChange.Ready
            PullState.Closed -> PullChange.Reopen
            PullState.Open, PullState.Merged -> null
        }.takeIf { canUpdate }

/** 自分の PR ではマージのボタンを、ほかの人の PR ではレビューのボタンを、残りの幅いっぱいに広げる */
@Composable
private fun Buttons(
    pull: Pull,
    state: PullUiState,
    onOpenReview: (commit: String) -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    val isChanging = state.progress.isChanging
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        pull.nextChange?.let { next ->
            OutlinedPillButton(
                onClick = { onPerform(PullAction.ChangeState(next)) },
                modifier = if (pull.isMine && pull.merge == null) Modifier.weight(1f) else Modifier,
                enabled = !isChanging,
            ) {
                // ほかの人の PR では、レビューのボタンに場所を譲る
                GlyphIcon(next.glyph, if (pull.isMine) null else next.label, strokeWidth = 2.2f)
                if (pull.isMine) Text(next.label)
            }
        }
        pull.merge?.let {
            MergeButton(
                pull,
                it,
                state.merging,
                enabled = !isChanging,
                onPerform,
                if (pull.isMine) Modifier.weight(1f) else Modifier,
            )
        }
        if (!pull.isMine) {
            ReviewButton(state.noteCount, onClick = { onOpenReview(pull.headCommit) }, Modifier.weight(1f))
        }
    }
}
