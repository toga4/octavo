package dev.clomie.octavo.feature.diff

import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** 同梱のコード用の書体が描く幅と、[columns] が数える幅を比べる。書体を変えたときに、食い違いに気付くためのテスト */
class FontWidthTest {
    private val font =
        Font(
            checkNotNull(FontMgr.default.makeFromFile("src/commonMain/composeResources/font/m_plus_1_code.ttf")),
            SIZE,
        ).apply { isLinearMetrics = true }

    @Test
    fun countsEveryCharacterInFontByItsWidth() {
        val codePoints = (0..MAX_CODE_POINT).toList()
        val glyphs = ShortArray(codePoints.size) { font.getUTF32Glyph(it) }
        val half = widthOf(glyphs[ASCII_ZERO])
        assertNotEquals(0f, half)
        assertTrue(codePoints.count { glyphs[it].toInt() != 0 } > MIN_GLYPHS, "書体の文字を読めていない")

        val mismatches =
            codePoints
                .filter { glyphs[it].toInt() != 0 }
                .mapNotNull { codePoint ->
                    val actual = (widthOf(glyphs[codePoint]) / half * 2).roundToInt() / 2
                    val counted = String(Character.toChars(codePoint)).columns()
                    "U+${codePoint.toString(16).uppercase()} 書体 $actual 桁 / columns() $counted 桁".takeIf {
                        actual != counted
                    }
                }

        assertEquals(emptyList(), mismatches)
    }

    private fun widthOf(glyph: Short) = font.getWidths(shortArrayOf(glyph)).single()

    private companion object {
        const val SIZE = 1000f
        const val ASCII_ZERO = '0'.code
        const val MIN_GLYPHS = 6000

        /** 割り当て済みの文字の終わり (CJK 互換漢字補助)。書体が持つ文字は、これより前にある */
        const val MAX_CODE_POINT = 0x2FA1F
    }
}
