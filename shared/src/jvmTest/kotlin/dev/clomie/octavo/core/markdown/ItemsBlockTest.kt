package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import dev.clomie.octavo.core.design.OctavoTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ItemsBlockTest {
    /** 端末の設定で文字を大きくしても、チェックボックスは文字と中心がそろい、同じくらいの大きさになる */
    @Test
    fun alignsCheckboxWithText() {
        for (fontScale in listOf(1f, 1.5f)) {
            val (box, text) = inkOf("""<ul><li class="task-list-item"><input type="checkbox"> 国</li></ul>""", fontScale)

            val shift = abs(box.center - text.center) / DENSITY
            assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
            val ratio = box.length.toFloat() / text.length
            assertTrue(ratio in 0.9f..1.25f, "文字の倍率が $fontScale のとき、文字の $ratio 倍の大きさになっている")
        }
    }

    /** 項目の頭の点も、文字と中心がそろい、見落とさない大きさになる */
    @Test
    fun alignsBulletWithText() {
        for (fontScale in listOf(1f, 1.5f)) {
            val (bullet, text) = inkOf("<ul><li>国</li></ul>", fontScale)

            val shift = abs(bullet.center - text.center) / DENSITY
            assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
            val ratio = bullet.length.toFloat() / text.length
            assertTrue(ratio in 0.35f..0.5f, "文字の倍率が $fontScale のとき、文字の $ratio 倍の大きさになっている")
        }
    }

    /** 項目の頭の印と、四角い字の「国」の、上の端から下の端まで (px) */
    private fun inkOf(
        html: String,
        fontScale: Float,
    ): Pair<IntRange, IntRange> {
        lateinit var pixels: PixelMap
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale)) {
                    OctavoTheme(darkTheme = false) {
                        Box(Modifier.testTag("item").background(Color.White)) {
                            MarkdownView(
                                readMarkdown(html),
                                MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                            )
                        }
                    }
                }
            }
            pixels = onNodeWithTag("item").captureToImage().toPixelMap()
        }
        val inked = (0 until pixels.width).filter { x -> pixels.rowsIn(x..x).any() }
        val boxEnd = inked.zipWithNext().first { (left, right) -> right - left > 1 }.first
        return pixels.inkIn(0..boxEnd) to pixels.inkIn(boxEnd + 1..inked.last())
    }

    private fun PixelMap.inkIn(columns: IntRange): IntRange = rowsIn(columns).toList().let { it.first()..it.last() }

    private fun PixelMap.rowsIn(columns: IntRange): Sequence<Int> =
        (0 until height).asSequence().filter { y -> columns.any { x -> this[x, y].red < INK } }

    private val IntRange.center: Float get() = (first + last) / 2f
    private val IntRange.length: Int get() = last - first + 1

    private companion object {
        const val DENSITY = 3f
        const val INK = 0.7f
    }
}
