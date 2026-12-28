package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import dev.clomie.octavo.core.github.PullState
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PullStateStyleTest {
    private val themes = listOf(DarkOctavoColors, LightOctavoColors)

    /** 一覧の行は画面の背景の上にあるため、アイコンの色は、背景との差が 3:1 以上になる */
    @Test
    fun drawsEveryIconVisibleOnBackground() {
        for (colors in themes) {
            for (state in PullState.entries) {
                val ratio = contrast(state.color(colors), colors.background)
                assertTrue(ratio >= MIN_CONTRAST, "$state の色の差は $ratio:1 しかない (暗い配色: ${colors.isDark})")
            }
        }
    }

    /** 緑を暗くすると、灰色の Draft と明るさがそろい、小さいアイコンでは色で見分けにくくなる */
    @Test
    fun distinguishesDraftFromOpen() {
        assertNotEquals(PullState.Draft.glyph, PullState.Open.glyph)
        for (colors in themes) {
            val difference = difference(PullState.Draft.color(colors), PullState.Open.color(colors))
            assertTrue(difference >= MIN_DIFFERENCE, "色の差は $difference しかない (暗い配色: ${colors.isDark})")
        }
    }

    /** 状態の色は、差分の行の印と、文字にも使う */
    @Test
    fun keepsAddedAndRemovedReadable() {
        for (colors in themes) {
            val pairs =
                listOf(colors.added to colors.addedBackground, colors.removed to colors.removedBackground) +
                    listOf(colors.added, colors.removed).flatMap {
                        listOf(it to colors.background, it to colors.surface)
                    }
            for ((color, background) in pairs) {
                val ratio = contrast(color, background)
                assertTrue(ratio >= MIN_TEXT_CONTRAST, "$color と $background の差は $ratio:1 しかない")
            }
        }
    }

    /** 状態の色は、並べて見せる。明度が離れると、1 つだけが浮く */
    @Test
    fun alignsLightnessOfStates() {
        for (colors in themes) {
            val lightness =
                listOf(colors.added, colors.removed, colors.accent, colors.done).map {
                    it.convert(ColorSpaces.Oklab).red
                }
            val spread = lightness.max() - lightness.min()
            assertTrue(spread <= MAX_LIGHTNESS_SPREAD, "明度の差が $spread ある (暗い配色: ${colors.isDark})")
        }
    }

    /** 人の目に見える色の違い。明るさ・赤と緑・黄と青の 3 つの軸で測った距離である */
    private fun difference(
        one: Color,
        other: Color,
    ): Float {
        val (a, b) = listOf(one, other).map { it.convert(ColorSpaces.Oklab) }
        return sqrt((a.red - b.red).pow(2) + (a.green - b.green).pow(2) + (a.blue - b.blue).pow(2))
    }

    /** バッジの背景は、Draft だけ、背景の上に描くアイコンの色と違う */
    @Test
    fun paintsBadgeWithIconColorExceptDraft() {
        for (colors in themes) {
            assertEquals(colors.line, PullState.Draft.badgeColor(colors))
            for (state in listOf(PullState.Open, PullState.Merged, PullState.Closed)) {
                assertEquals(state.color(colors), state.badgeColor(colors))
            }
        }
    }

    private companion object {
        const val MIN_CONTRAST = 3f
        const val MIN_TEXT_CONTRAST = 4.5f
        const val MIN_DIFFERENCE = 0.13f
        const val MAX_LIGHTNESS_SPREAD = 0.08f
    }
}
