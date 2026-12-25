package dev.clomie.octavo.core.design

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.settings.LineDisplay

/** 画面に収まらない行の見せ方を切り替えるボタン。今の見せ方を印で示す */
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
            LineDisplay.Wrap -> Triple(Glyph.Wrap, "折り返して表示中", LineDisplay.Scroll)
            LineDisplay.Scroll -> Triple(Glyph.Scroll, "横に送って表示中", LineDisplay.Wrap)
        }
    GlyphButton(glyph, description, onClick = { onChange(next) }, modifier, size, glyphSize, tint)
}
