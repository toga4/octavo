package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteBubble

/** 書いた行が見つからないコメント。何について書いたかが分かるように、書いた時点のコードも見せる */
@Composable
internal fun DetachedNotes(
    notes: List<Note>,
    layout: FileLayout,
    onRemove: (Int) -> Unit,
) {
    Column {
        notes.forEach { note -> NoteWithCode(note, layout, onRemove = { onRemove(note.id) }) }
    }
}

/** 書いた時点のコードと、そのコメント。その行が今の差分に出ていない所に置く */
@Composable
internal fun NoteWithCode(
    note: Note,
    layout: FileLayout,
    onRemove: () -> Unit,
) {
    Column(Modifier.besideGutter(layout), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CodeSnippet(note.code, note.side, layout.metrics.style)
        NoteBubble(note, onRemove, showsRange = true)
    }
}

/** 行番号の列を空けて、コードの幅に置く */
internal fun Modifier.besideGutter(layout: FileLayout): Modifier =
    padding(start = layout.gutterWidth, top = 4.dp, end = 8.dp, bottom = 6.dp)
