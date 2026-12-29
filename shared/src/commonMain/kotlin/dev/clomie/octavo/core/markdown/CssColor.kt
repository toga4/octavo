package dev.clomie.octavo.core.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** SVG と図の配色に書く、`#rrggbb` の形。透明度は捨てる */
internal fun Color.toCss(): String = "#" + toArgb().toHexString().takeLast(6)
