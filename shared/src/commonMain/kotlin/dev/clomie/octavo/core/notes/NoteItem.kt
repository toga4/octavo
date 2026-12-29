package dev.clomie.octavo.core.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.diff.CodeSnippet

/** コピーするコメントを並べる画面の 1 件。ファイル名・行・コードも見せる */
@Composable
fun NoteItem(
    note: Note,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = OctavoTheme.type
    Column(modifier) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        Column(Modifier.padding(top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(placeText(note.path, note.range), style = type.label.copy(fontSize = 12.sp))
            CodeSnippet(note.path, note.code, note.side, type.code(11.sp))
            NoteBubble(note, onRemove, showsRange = false)
        }
    }
}

/** 自分のコメントの吹き出し。コピーしたコメントは、印の色を外してチェックを付ける */
@Composable
fun NoteBubble(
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
        // 1 行の文は、右のボタンと中心がそろう
        Column(Modifier.weight(1f).padding(vertical = 7.5.dp)) {
            if (showsRange) {
                Text(note.range, style = OctavoTheme.type.meta.copy(fontSize = 11.sp), color = colors.subtle)
            }
            val style = OctavoTheme.type.body.copy(fontSize = 12.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (note.isHanded) {
                    GlyphIcon(
                        Glyph.Check,
                        "Copied comment",
                        Modifier.centerOnFirstLine(style, 13.dp),
                        size = 13.dp,
                        tint = colors.subtle,
                        strokeWidth = 3f,
                    )
                }
                Text(note.text, style = style)
            }
        }
        GlyphButton(
            Glyph.Close,
            "Delete comment",
            onRemove,
            size = 34.dp,
            glyphSize = 14.dp,
            tint = colors.subtle,
        )
    }
}

/** 自分のコメントの吹き出しの形 */
internal val BubbleShape = RoundedCornerShape(topStart = 3.dp, topEnd = 10.dp, bottomEnd = 10.dp, bottomStart = 10.dp)

/** GitHub にある、自分のコメントの吹き出し。[NoteBubble] から、端末にあるコメントだけの印とボタンを除いたもの */
@Composable
fun NoteText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
    modifier =
        modifier
            .fillMaxWidth()
            .background(OctavoTheme.colors.markBackground, BubbleShape)
            .padding(horizontal = 10.dp, vertical = 7.5.dp),
)
