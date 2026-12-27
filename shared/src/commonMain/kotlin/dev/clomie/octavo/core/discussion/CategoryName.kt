package dev.clomie.octavo.core.discussion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 絵文字の付いた、カテゴリの名前 */
@Composable
fun CategoryName(
    category: DiscussionCategory,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium),
    color: Color = Color.Unspecified,
) = Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Text(category.emoji, style = style)
    Text(category.name, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
