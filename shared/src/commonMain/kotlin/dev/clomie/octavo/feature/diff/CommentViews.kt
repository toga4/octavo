package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteBubble
import dev.clomie.octavo.core.talk.Talk

/** 差分の行の下に会話を見せる部品。`showsCode` なら、書いた時点のコードも見せる */
internal typealias TalkSlot = @Composable (talk: Talk, showsCode: Boolean, modifier: Modifier) -> Unit

/** 行と、その下の会話・コメントでできること */
internal class RowActions(
    val canSelect: Boolean,
    val onPerform: (DiffAction) -> Unit,
    val onOpenInBrowser: (String) -> Unit,
    val talkSlot: TalkSlot,
    /** 変えた画像を見せるために使う */
    val markdown: MarkdownActions,
) {
    fun removeNote(id: Int) = onPerform(NoteAction.Remove(id))
}

/** [row] の下に見せる会話とコメント。省いた所の下では、書いた時点のコードも見せる */
@Composable
internal fun ColumnScope.CommentsBelow(
    section: DiffSection.File,
    row: DiffRow,
    layout: FileLayout,
    actions: RowActions,
) = Comments(
    section.talks.byRow[row.key].orEmpty(),
    section.notes.byRow[row.key].orEmpty(),
    layout,
    showsCode = row is DiffRow.Gap,
    actions,
)

/** 会話の後に、自分のコメントを並べる */
@Composable
internal fun ColumnScope.Comments(
    talks: List<Talk>,
    notes: List<Note>,
    layout: FileLayout,
    showsCode: Boolean,
    actions: RowActions,
) {
    val modifier = Modifier.besideGutter(layout)
    // 書いた時点のコードも見せる会話は、上の行の続きではないため、行番号の列も使って広く見せる
    val talkModifier = if (showsCode) Modifier.padding(8.dp, 4.dp, 8.dp, 6.dp) else modifier
    talks.forEach { talk -> key(talk.id) { actions.talkSlot(talk, showsCode, talkModifier) } }
    notes.forEach { note ->
        if (showsCode) {
            NoteWithCode(note, layout, onRemove = { actions.removeNote(note.id) }, modifier)
        } else {
            NoteBubble(note, onRemove = { actions.removeNote(note.id) }, modifier)
        }
    }
}

/** 書いた時点のコードと、そのコメント。その行が今の差分に出ていない所に置く */
@Composable
internal fun NoteWithCode(
    note: Note,
    layout: FileLayout,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CodeSnippet(note.path, note.code, note.side, layout.style)
        NoteBubble(note, onRemove, showsRange = true)
    }
}

/** 行番号の列を空けて、コードの幅に置く */
internal fun Modifier.besideGutter(layout: FileLayout): Modifier =
    padding(start = layout.gutterWidth, top = 4.dp, end = 8.dp, bottom = 6.dp)
