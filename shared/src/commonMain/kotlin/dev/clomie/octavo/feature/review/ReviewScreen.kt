package dev.clomie.octavo.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorField
import dev.clomie.octavo.core.editor.FormatBar
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.mention.ListPlace
import dev.clomie.octavo.core.mention.MentionBox
import dev.clomie.octavo.core.notes.NoteItem

@Composable
fun ReviewRoute(
    viewModel: ReviewViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ReviewScreen(state, viewModel::perform, onClose, modifier)
}

/** 結論と、差分へのコメントと、PR 全体へのコメントをまとめて送る。GitHub にある書きかけのレビューも、一緒に送るか捨てる */
@Composable
fun ReviewScreen(
    state: ReviewUiState,
    onPerform: (ReviewAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = rememberTextFieldState(state.text)
    var isWriting by remember { mutableStateOf(false) }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(draft) {
        snapshotFlow { draft.text.toString() }.collect { currentOnPerform(ReviewAction.Write(it)) }
    }
    LaunchedEffect(state.isSent) { if (state.isSent) currentOnClose() }
    val send = { onPerform(ReviewAction.Send(draft.text.toString())) }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Header(state, onClose)
        state.progress.error?.let { error ->
            ErrorRow(error, onRetry = { onPerform(ReviewAction.Load) }.takeIf { state.target == null })
        }
        VerdictChoice(state, onChoose = { onPerform(ReviewAction.Choose(it)) })
        MentionBox(
            draft,
            state.people,
            ListPlace.Below,
            onFind = { onPerform(ReviewAction.FindPeople(it)) },
            // 候補は、下に並ぶコメントに重ねる
            Modifier.zIndex(1f).padding(start = ScreenEdge, top = 6.dp, end = 2.dp, bottom = 12.dp),
        ) {
            EditorField(
                draft,
                remember { FocusRequester() },
                rememberEditorSize(),
                Modifier.onFocusChanged { isWriting = it.isFocused },
            )
        }
        Comments(state, onPerform, Modifier.weight(1f))
        if (isWriting) {
            FormatBar(
                draft,
                Modifier
                    .background(OctavoTheme.colors.raised)
                    .padding(start = ScreenEdge, top = 2.dp, bottom = 6.dp),
            ) { SendButton(state, draft, send) { GlyphIcon(Glyph.Send, "Submit", size = 17.dp, strokeWidth = 2.2f) } }
        } else {
            HorizontalDivider(color = OctavoTheme.colors.line)
            SendButton(
                state,
                draft,
                send,
                Modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
            ) { Text(if (state.count == 0) "Submit" else "Submit ${state.count}") }
        }
    }
}

@Composable
private fun Header(
    state: ReviewUiState,
    onClose: () -> Unit,
) {
    val subtle = OctavoTheme.colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = ScreenEdge, end = 4.dp),
    ) {
        Text("Submit review", style = OctavoTheme.type.heading)
        Text("${state.ref.repo} #${state.ref.number}", style = OctavoTheme.type.meta, color = subtle, maxLines = 1)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            state.target?.author?.let {
                Avatar(it, size = 16.dp)
                Text(it.name, style = OctavoTheme.type.meta, color = subtle, maxLines = 1)
            }
        }
        GlyphButton(Glyph.Close, "Close", onClose)
    }
}

/** 自分の PR には、GitHub が Comment だけを受け付ける */
@Composable
private fun VerdictChoice(
    state: ReviewUiState,
    onChoose: (Verdict) -> Unit,
) {
    val isMine = state.target?.isMine == true
    SegmentedChoice(
        Verdict.entries.map {
            Segment(it, it.label, it.glyph, it.color, enabled = !isMine || it == Verdict.Comment)
        },
        state.verdict,
        onChoose,
        Modifier.padding(horizontal = ScreenEdge),
        isWide = true,
    )
}

/** 一緒に送るコメント。端末にあるものの下に、GitHub にあるものを並べる */
@Composable
private fun Comments(
    state: ReviewUiState,
    onPerform: (ReviewAction) -> Unit,
    modifier: Modifier = Modifier,
) = LazyColumn(modifier, contentPadding = PaddingValues(start = ScreenEdge, end = ScreenEdge, bottom = 12.dp)) {
    items(state.sentNotes, key = { it.id }) { note ->
        NoteItem(note, onRemove = { onPerform(ReviewAction.RemoveNote(note.id)) })
    }
    state.pending?.let {
        pendingItems(it, !state.progress.isChanging, onDiscard = { onPerform(ReviewAction.Discard) })
    }
}

@Composable
private fun SendButton(
    state: ReviewUiState,
    draft: TextFieldState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    PillButton(
        onClick = onClick,
        enabled = !state.progress.isChanging && state.canSend(draft.text.toString()),
        color = state.verdict.color,
        contentColor = OctavoTheme.colors.background,
        modifier = modifier,
    ) { content() }
}

private val Verdict.label: String
    get() =
        when (this) {
            Verdict.Comment -> "Comment"
            Verdict.Approve -> "Approve"
            Verdict.RequestChanges -> "Request changes"
        }

private val Verdict.glyph: Glyph
    get() =
        when (this) {
            Verdict.Comment -> Glyph.Talk
            Verdict.Approve -> Glyph.Check
            Verdict.RequestChanges -> Glyph.Changes
        }

private val Verdict.color: Color
    @Composable get() =
        when (this) {
            Verdict.Comment -> OctavoTheme.colors.text
            Verdict.Approve -> OctavoTheme.colors.added
            Verdict.RequestChanges -> OctavoTheme.colors.removed
        }
