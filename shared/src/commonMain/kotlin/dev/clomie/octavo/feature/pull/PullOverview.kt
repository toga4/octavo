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
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.find.findMoverSpaceAtEdge
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlinx.coroutines.launch

/** 概要のタブ。CI の結果・レビュアー・ラベルと、本文。その下に、マージなどのボタンを置く */
@Composable
internal fun PullOverview(
    state: PullUiState,
    /** 会話への入力欄を開いている。ボタンを隠して、場所を譲る */
    isWriting: Boolean,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onOpenItem: (ItemRef) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenLabel: (Label) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    /** 本文の中を探す操作を、上のバーに渡す */
    holdFind: @Composable (FindControl) -> Unit,
    actions: MarkdownActions,
) = Column(Modifier.fillMaxSize()) {
    val pull = state.pull ?: return@Column
    val search =
        rememberMarkdownSearch(
            listOf(FindableItem("body", listOf(pull.body))),
            "Find in description",
            actions,
            covered = findMoverSpaceAtEdge(),
        )
    holdFind(search.control)
    // 探している間は、押し間違えないように、右下のボタンの近くからマージなどのボタンを隠す
    val showsButtons = !isWriting && !search.isOpen && pull.hasButtons
    // 下に置くものが無ければ、本文の終わりを、端末のナビゲーションバーの上まで送れるようにする
    val bottom =
        if (isWriting || showsButtons) WindowInsets() else WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Description(
        pull,
        state,
        bottom,
        search.control.takeIf { search.isOpen && !isWriting },
        onPerform,
        onOpenChecks,
        onOpenTalk,
        onOpenItem,
        onOpenArtifact,
        onOpenLabel,
        onOpenInBrowser,
        search.actions,
        Modifier.weight(1f),
    )
    if (showsButtons) PullButtons(pull, state, onPerform)
}

/** 本文まで。マージできない理由は、その上に重ねる */
@Composable
private fun Description(
    pull: Pull,
    state: PullUiState,
    /** 終わりに空ける余白 */
    bottom: WindowInsets,
    /** 本文の中を探す操作。探していなければ null */
    find: FindControl?,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onOpenItem: (ItemRef) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenLabel: (Label) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    // 理由の吹き出しの影が、下のボタンを暗くしないように切る
    Box(modifier.fillMaxSize().clipToBounds()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .windowInsetsPadding(bottom)
                .padding(top = 6.dp, bottom = if (find == null) 12.dp else FindMoverSpace),
        ) {
            PullFacts(pull, state, onPerform, onOpenChecks, onOpenItem, onOpenArtifact, onOpenLabel)
            Column(Modifier.padding(horizontal = ScreenEdge)) {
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
        if (find != null) {
            FindMover(find)
        } else if (state.merging.step == Merging.Step.Explaining) {
            val scope = rememberCoroutineScope()
            MergeReasons(
                pull,
                state.merging,
                onPerform,
                onOpenChecks,
                onOpenTalk,
                onShowReviewers = { scope.launch { scroll.animateScrollTo(0) } },
                onOpenItem,
                onOpenInBrowser,
            )
        }
    }
}

/** 概要の下のボタンか、マージを確かめる表示 */
@Composable
private fun PullButtons(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
) {
    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.merging.step == Merging.Step.Confirming) {
            MergeConfirmation(pull, state.merging, state.progress.isChanging, onPerform)
        } else {
            Buttons(pull, state, onPerform)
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

/** 下に置くボタンがある */
private val Pull.hasButtons: Boolean get() = nextChange != null || merge != null

/** マージのボタンを、残りの幅いっぱいに広げる。無ければ、状態を変えるボタンを広げる */
@Composable
private fun Buttons(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
) {
    val isChanging = state.progress.isChanging
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
    ) {
        pull.nextChange?.let { next ->
            OutlinedPillButton(
                onClick = { onPerform(PullAction.ChangeState(next)) },
                modifier = if (pull.merge == null) Modifier.weight(1f) else Modifier,
                enabled = !isChanging,
            ) {
                GlyphIcon(next.glyph, null, strokeWidth = 2.2f)
                Text(next.label)
            }
        }
        pull.merge?.let {
            MergeButton(
                pull,
                it,
                state.merging,
                enabled = !isChanging,
                onPerform,
                Modifier.weight(1f),
            )
        }
    }
}
