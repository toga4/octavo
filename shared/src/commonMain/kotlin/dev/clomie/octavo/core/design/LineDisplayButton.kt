package dev.clomie.octavo.core.design

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.settings.LineDisplay

/** 画面に収まらない行の見せ方を切り替えるボタン。押した後の見せ方を印で示す */
@Composable
fun LineDisplayButton(
    lineDisplay: LineDisplay,
    onChange: (LineDisplay) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    glyphSize: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
) {
    val (glyph, description, next) =
        when (lineDisplay) {
            LineDisplay.Wrap -> Triple(Glyph.Scroll, "Scroll long lines", LineDisplay.Scroll)
            LineDisplay.Scroll -> Triple(Glyph.Wrap, "Wrap long lines", LineDisplay.Wrap)
        }
    GlyphButton(glyph, description, onClick = { onChange(next) }, modifier, size, glyphSize, tint)
}
