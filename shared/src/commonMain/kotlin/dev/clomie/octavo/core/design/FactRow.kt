package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 見出しの下に並べる、押して詳しく見られる行。左の [text] に関わる短い [detail] を、右端に置く */
@Composable
fun FactRow(
    glyph: Glyph,
    tint: Color,
    text: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.body,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 35.dp),
        ) {
            GlyphIcon(glyph, null, tint = tint, strokeWidth = 2.2f)
            Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                detail,
                style = OctavoTheme.type.body.copy(fontSize = 12.sp),
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}
