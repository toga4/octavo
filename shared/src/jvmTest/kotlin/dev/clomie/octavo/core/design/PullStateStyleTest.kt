package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.clomie.octavo.core.github.PullState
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

    @Test
    fun distinguishesDraftFromOpen() {
        for (colors in themes) {
            assertNotEquals(PullState.Draft.color(colors), PullState.Open.color(colors))
            assertNotEquals(PullState.Draft.glyph, PullState.Open.glyph)
        }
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

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private companion object {
        const val MIN_CONTRAST = 3.0
    }
}
