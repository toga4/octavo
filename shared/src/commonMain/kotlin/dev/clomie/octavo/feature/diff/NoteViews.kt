package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.notes.Note

/** 自分のコメントの吹き出し。渡したコメントは、印の色を外してチェックを付ける */
@Composable
internal fun NoteBubble(
    note: Note,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    showsRange: Boolean = note.start != note.end,
) {
    val colors = OctavoTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(if (note.isHanded) colors.raised else colors.markBackground, BubbleShape)
            .padding(start = 10.dp),
    ) {
        Column(Modifier.weight(1f).padding(top = 5.dp, bottom = 6.dp)) {
            if (showsRange) {
                Text(note.range, style = OctavoTheme.type.meta.copy(fontSize = 11.sp), color = colors.subtle)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (note.isHanded) {
                    GlyphIcon(
                        Glyph.Check,
                        "渡したコメント",
                        Modifier.padding(top = 3.dp),
                        size = 13.dp,
                        tint = colors.subtle,
                        strokeWidth = 3f,
                    )
                }
                Text(note.text, style = OctavoTheme.type.body.copy(fontSize = 12.5.sp))
            }
        }
        GlyphButton(
            Glyph.Close,
            "このコメントを消す",
            onRemove,
            size = 34.dp,
            glyphSize = 14.dp,
            tint = colors.subtle,
        )
    }
}

/** 書いた行が見つからないコメント。何について書いたかが分かるように、書いた時点のコードも見せる */
@Composable
internal fun DetachedNotes(
    notes: List<Note>,
    layout: FileLayout,
    onRemove: (Int) -> Unit,
) {
    Column {
        notes.forEach { note ->
            Column(Modifier.besideGutter(layout), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NoteCode(note, layout.metrics.style)
                NoteBubble(note, { onRemove(note.id) }, showsRange = true)
            }
        }
    }
}

/** 行番号の列を空けて、コードの幅に置く */
internal fun Modifier.besideGutter(layout: FileLayout): Modifier =
    padding(start = layout.gutterWidth, top = 4.dp, end = 8.dp, bottom = 6.dp)

/** コメントを付けた行の、書いた時点のコード */
@Composable
internal fun NoteCode(
    note: Note,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Text(
        note.code.joinToString("\n") { it.expandTabs() }.trimIndent(),
        style = style,
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    if (note.side == Note.Side.After) colors.addedBackground else colors.removedBackground,
                    RoundedCornerShape(6.dp),
                ).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

private val BubbleShape = RoundedCornerShape(topStart = 3.dp, topEnd = 10.dp, bottomEnd = 10.dp, bottomStart = 10.dp)
