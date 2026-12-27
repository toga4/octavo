package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** 画面の中身が空のときに、中身の代わりに見せるアイコンと文。[glyph] は、画面に並べるもののアイコンにする */
@Composable
fun EmptyNotice(
    glyph: Glyph,
    text: String,
    modifier: Modifier = Modifier,
) = Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 48.dp),
) {
    GlyphIcon(glyph, null, size = 28.dp, tint = OctavoTheme.colors.line)
    Text(text, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle, textAlign = TextAlign.Center)
}
