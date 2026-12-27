package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 利用者かリポジトリの紹介に並べる、短い事実。何のことかを [glyph] で示す */
@Composable
fun Fact(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.heightIn(min = 30.dp),
) {
    GlyphIcon(glyph, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
    content()
}

@Composable
fun FactText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(text, modifier, style = OctavoTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
