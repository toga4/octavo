package dev.clomie.octavo.feature.recheck

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.CodeBand
import dev.clomie.octavo.core.diff.CodeShape
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.notes.BubbleShape
import dev.clomie.octavo.core.notes.Note

/** コピーしたコメントと、その行がどう直ったか */
@Composable
internal fun TracedNotes(
    state: RecheckUiState,
    onOpen: (Note) -> Unit,
    onHandAgain: (Note) -> Unit,
    onFinish: (Note) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        if (state.notes.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Copy comments to check here whether they were addressed",
                    style = OctavoTheme.type.body,
                    color = OctavoTheme.colors.subtle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                )
            }
        }
        items(state.notes, key = { it.id }) { note ->
            TracedNote(
                note = note,
                trace = state.traces[note],
                onOpen = { onOpen(note) },
                onHandAgain = { onHandAgain(note) },
                onFinish = { onFinish(note) },
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

@Composable
private fun TracedNote(
    note: Note,
    trace: Trace?,
    onOpen: () -> Unit,
    onHandAgain: () -> Unit,
    onFinish: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            Modifier
                .clickable(onClickLabel = "View in diff", onClick = onOpen)
                .padding(start = 12.dp, top = 5.dp, bottom = 9.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(24.dp).padding(end = 3.dp),
        ) {
            TraceIcon(trace)
            Place(note, trace, Modifier.weight(1f))
            // 押せる広さを保ったまま、見出しの行を詰める
            val button = Modifier.requiredSize(36.dp)
            GlyphButton(Glyph.Copy, "Copy again", onHandAgain, button, glyphSize = 16.dp, tint = colors.subtle)
            GlyphButton(Glyph.Check, "Mark as done", onFinish, button, glyphSize = 17.dp, strokeWidth = 2.6f)
        }
        Text(
            note.text,
            style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
            modifier =
                Modifier
                    .padding(end = 12.dp)
                    .fillMaxWidth()
                    .background(colors.markBackground, BubbleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        TracedCode(note, trace, Modifier.padding(end = 12.dp))
    }
}

@Composable
private fun TraceIcon(trace: Trace?) {
    val colors = OctavoTheme.colors
    val (glyph, label, tint) =
        when (trace) {
            null -> Triple(Glyph.Running, "Checking", colors.subtle)
            is Trace.Changed -> Triple(Glyph.Check, "Lines changed", colors.added)
            is Trace.Kept -> Triple(Glyph.Minus, "Lines unchanged", colors.subtle)
            Trace.Lost -> Triple(Glyph.Exclamation, "Lines can't be traced", colors.removed)
        }
    GlyphIcon(glyph, label, size = 14.dp, tint = tint, strokeWidth = 3f)
}

/** ファイル名と行。行を追えなければ、書いた時点のコミットも見せる */
@Composable
private fun Place(
    note: Note,
    trace: Trace?,
    modifier: Modifier = Modifier,
) {
    val type = OctavoTheme.type
    Row(modifier, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Text(
            placeText(note.path, (trace?.place ?: note.anchor).range),
            style = type.body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trace == Trace.Lost && note.commit != null) {
            Text(note.commit.shortCommit(), style = type.metaCode, color = OctavoTheme.colors.subtle, maxLines = 1)
        }
    }
}

/** 変わった行は、前と今を上下に並べる */
@Composable
private fun TracedCode(
    note: Note,
    trace: Trace?,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.code(11.sp)
    Column(modifier.clip(CodeShape)) {
        if (trace is Trace.Changed) {
            CodeBand(note.path, note.code, colors.removedBackground, style, maxLines = MAX_LINES)
            trace.place?.let { CodeBand(note.path, it.code, colors.addedBackground, style, maxLines = MAX_LINES) }
        } else {
            CodeBand(note.path, note.code, colors.surface, style, maxLines = MAX_LINES)
        }
    }
}

/** これより長いコードは省く。すべての行は、押して開いた差分で読める */
private const val MAX_LINES = 12
