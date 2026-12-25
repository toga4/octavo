package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.notes.HandBar
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteItem
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.notes.unhanded

/** 書いたコメントを、CI の [failures] も添えて、まとめてコピーして Claude に渡す */
@Composable
fun NotesPanel(
    number: Int,
    notes: List<Note>,
    failures: List<FailedCheck>,
    onPerform: (NoteAction) -> Unit,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    // コピーした後も、渡したコメントをそのまま見せる
    val ids = rememberSaveable { notes.toHand().map { it.id } }
    val shown = notes.filter { it.id in ids }
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(Unit) { currentOnPerform(NoteAction.FindFailures) }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) { append("#$number ") }
                    append("コメント ${shown.size}")
                },
                style = OctavoTheme.type.heading,
                modifier = Modifier.weight(1f),
            )
            GlyphButton(Glyph.Close, "閉じて差分に戻る", onClose)
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(shown, key = { it.id }) { note ->
                NoteItem(note, onRemove = { onPerform(NoteAction.Remove(note.id)) })
            }
        }
        HorizontalDivider(color = colors.line)
        HandBar(
            Handoff(shown, failures),
            optional = Handoff.Part.Failures,
            onHand = {
                onCopy(it.toMessage())
                onPerform(NoteAction.Hand(it.noteIds))
            },
        )
    }
}

/** まだ渡していないコメント。すべて渡した後は、もう一度渡せるようにすべてを返す */
internal fun List<Note>.toHand(): List<Note> = unhanded().ifEmpty { this }
