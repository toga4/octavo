package dev.clomie.octavo.core.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 文の下の、リアクションと同じ行に置くボタン */
@Composable
fun PostButton(
    text: String,
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = OctavoTheme.colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 32.dp)
                .padding(horizontal = 8.dp),
    ) {
        GlyphIcon(glyph, null, size = 13.dp, tint = color, strokeWidth = 2.6f)
        Text(text, style = OctavoTheme.type.label.copy(fontSize = 12.5.sp), color = color)
    }
}
