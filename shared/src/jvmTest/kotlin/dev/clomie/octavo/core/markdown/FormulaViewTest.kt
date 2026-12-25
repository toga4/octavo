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
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.MathJaxTest
import dev.clomie.octavo.installEmbeddedImages
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FormulaViewTest {
    /** ベースラインに足の着く「H」を、文と数式で並べ、下の端の位置を画素で比べる */
    @Test
    fun alignsBaselineWithText() {
        // 上に高い数式と、下に深い数式とで、寄せる端が変わる
        for (source in listOf("\\mathrm{H}", "\\mathrm{H}^{2^{2^2}}", "\\mathrm{H}\\rule[-2em]{0em}{0em}")) {
            for (fontScale in listOf(1f, 1.5f)) {
                val (text, formula) = bottomsOf(source, fontScale)
                val shift = abs(text - formula) / DENSITY
                assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、$source が $shift dp ずれている")
            }
        }
    }

    /** 文の「H」と、数式の「H」の下の端 (px) */
    private fun bottomsOf(
        source: String,
        fontScale: Float,
    ): Pair<Int, Int> {
        installEmbeddedImages()
        val actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers(formula = MathJaxTest.MathJax))
        runBlocking { actions.formulas.draw(Formula(source, isBlock = false)) }
        lateinit var pixels: PixelMap
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale)) {
                    OctavoTheme(darkTheme = false) {
                        Box(Modifier.testTag("line").background(Color.White)) {
                            MarkdownView(readMarkdown("<p>H <math-renderer>$$source$</math-renderer></p>"), actions)
                        }
                    }
                }
            }
            pixels = onNodeWithTag("line").captureToImage().toPixelMap()
        }
        val inked = (0 until pixels.width).filter { x -> pixels.bottomIn(x..x) != null }
        val gaps = inked.zipWithNext().filter { (left, right) -> right - left > 1 }
        val formula = gaps.first().second..(gaps.getOrNull(1)?.first ?: inked.last())
        return checkNotNull(pixels.bottomIn(0..gaps.first().first)) to checkNotNull(pixels.bottomIn(formula))
    }

    private fun PixelMap.bottomIn(columns: IntRange): Int? =
        (0 until height).lastOrNull { y -> columns.any { x -> this[x, y].red < INK } }

    private companion object {
        const val DENSITY = 3f
        const val INK = 0.7f
    }
}
