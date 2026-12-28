package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit

/** [content] を、文字・余白・アイコンの比率を保ったまま、[scale] 倍の大きさで描く */
@Composable
fun Scaled(
    scale: Float,
    content: @Composable () -> Unit,
) {
    val base = LocalDensity.current
    val density = remember(base, scale) { if (scale == 1f) base else ScaledDensity(base, scale) }
    CompositionLocalProvider(LocalDensity provides density, content)
}

/** 文字の大きさの設定は、端末の [base] に従う。Android は、大きい文字ほど拡大を抑えるため、自分で計算しない */
private class ScaledDensity(
    private val base: Density,
    scale: Float,
) : Density {
    override val density = base.density * scale
    override val fontScale get() = base.fontScale

    override fun TextUnit.toDp(): Dp = with(base) { toDp() }

    override fun Dp.toSp(): TextUnit = with(base) { toSp() }
}

/**
 * 別の窓に描くものを、呼び出した画面と同じ大きさにする。
 *
 * Android では、メニューやダイアログが別の窓になり、その中では [LocalDensity] が端末の値に戻る。
 */
class WindowScale internal constructor(
    private val density: Density,
) {
    @Composable
    fun Content(content: @Composable () -> Unit) = CompositionLocalProvider(LocalDensity provides density, content)

    /** 窓の枠の形。枠は [Content] の外にあるため、角の丸みを呼び出した画面の大きさで決める */
    fun shape(shape: Shape): Shape =
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density,
            ): Outline = shape.createOutline(size, layoutDirection, this@WindowScale.density)
        }
}

@Composable
fun rememberWindowScale(): WindowScale {
    val density = LocalDensity.current
    return remember(density) { WindowScale(density) }
}
