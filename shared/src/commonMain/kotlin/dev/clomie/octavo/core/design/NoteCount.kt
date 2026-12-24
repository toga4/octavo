package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** 自分が書いて、まだ渡していないコメントの数 */
@Composable
fun NoteCount(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .background(colors.mark, CircleShape)
                .padding(horizontal = 7.dp)
                .semantics(mergeDescendants = true) { contentDescription = "渡していないコメント $count" },
    ) {
        GlyphIcon(Glyph.Talk, null, size = 11.dp, tint = colors.onMark, strokeWidth = 2.8f)
        Text(
            "$count",
            style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onMark,
        )
    }
}
