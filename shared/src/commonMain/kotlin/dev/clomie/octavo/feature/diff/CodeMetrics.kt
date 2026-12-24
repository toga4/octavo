package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoTheme

/** コードの文字の大きさから決まる寸法 */
@Immutable
class CodeMetrics(
    val style: TextStyle,
    /** 半角 1 文字の幅 (px)。全角はちょうど 2 倍になる */
    val charWidth: Float,
    private val density: Density,
) {
    /** 幅 [width] に収まる半角の文字数 */
    fun columnsIn(width: Dp): Int = with(density) { (width.toPx() / charWidth).toInt() }

    /** 行番号と符号の列の幅 */
    fun gutterWidth(maxNumber: Int): Dp =
        with(density) { (charWidth * (gutterDigits(maxNumber) + 1)).toDp() } + GUTTER_PADDING

    private companion object {
        val GUTTER_PADDING = 10.dp
    }
}

/** 行番号の桁数。短いファイルでも、ファイルごとに列の幅が変わって見えないように、下限を設ける */
internal fun gutterDigits(maxNumber: Int) = maxNumber.toString().length.coerceAtLeast(4)

@Composable
fun rememberCodeMetrics(codeSize: Int): CodeMetrics {
    val style =
        OctavoTheme.type.code(codeSize.sp)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 1)
    return remember(style, density) {
        val sample = measurer.measure("0".repeat(SAMPLE), style, softWrap = false)
        CodeMetrics(style, sample.size.width / SAMPLE.toFloat(), density)
    }
}

private const val SAMPLE = 100
