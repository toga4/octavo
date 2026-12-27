package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 題名の下に並べる行のまとまり。薄い背景に置き、続く本文や一覧との境目を見せる。
 *
 * 周りの文を左右に [ScreenEdge] だけ空けて置くと、中の行と左端がそろう。
 */
@Composable
fun FactPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier
        .fillMaxWidth()
        .padding(horizontal = ScreenEdge - InsidePadding, vertical = 4.dp)
        .background(OctavoTheme.colors.surface, RoundedCornerShape(10.dp))
        .padding(horizontal = InsidePadding, vertical = 3.dp),
    content = content,
)

/** [FactPanel] の行の、左端のアイコン。値だけでは何の行か分からないときは、[showsName] で [name] も見せる */
@Composable
fun FactLabel(
    glyph: Glyph,
    name: String,
    showsName: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = OctavoTheme.colors.subtle,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(11.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier,
) {
    GlyphIcon(glyph, if (showsName) null else name, tint = tint)
    if (showsName) Text(name, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle, maxLines = 1)
}

/** 属性の行に並べる値。名前より目立たせる */
@Composable
fun FactValue(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

private val InsidePadding = 8.dp
