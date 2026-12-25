package dev.clomie.octavo.feature.diff

import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.TextLine
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 同梱のコード用の書体が描く幅と、[columns] が数える幅を比べる。書体を変えたときに、はみ出しに気付くためのテスト */
class FontWidthTest {
    private val font =
        Font(
            checkNotNull(FontMgr.default.makeFromFile("src/commonMain/composeResources/font/hackgen_regular.ttf")),
            SIZE,
        ).apply { isLinearMetrics = true }
    private val half = TextLine.make("0", font).width

    /** 狭く数えると、行が右端からはみ出す。単独では使わない結合文字は、前の文字と合わせて別に確かめる */
    @Test
    fun neverCountsNarrowerThanFont() {
        val codePoints = (0..MAX_CODE_POINT).filter { font.getUTF32Glyph(it).toInt() != 0 }
        assertTrue(codePoints.size > MIN_GLYPHS, "書体の文字を読めていない")

        val narrow =
            codePoints
                .filter { Character.getType(it).toByte() !in CombiningMarks }
                .map { String(Character.toChars(it)) }
                .filter { it.columns() < it.drawnColumns() }

        assertEquals(emptyList(), narrow)
    }

    /** よく使う文字を広く数えると、右に空きがあるのに折り返す */
    @Test
    fun countsCommonCharactersExactly() {
        val common = (' '..'~').toList() + ('ぁ'..'ん') + ('ァ'..'ヶ') + ('ｱ'..'ﾝ') + "、。「」（）ー々漢字".toList()

        assertEquals(emptyList(), common.map { "$it" }.filter { it.columns() != it.drawnColumns() })
    }

    /** 結合文字は、前の文字と合わせて全角の 1 文字になることがある */
    @Test
    fun countsCombinedCharacters() {
        for (text in listOf("e\u0301", "x\u0301", "x\u0302\u0301", "か\u3099", "あ\u3099")) {
            assertTrue(text.columns() >= text.drawnColumns(), text)
        }
    }

    /** 書体が描く幅を、半角を 1 として測る */
    private fun String.drawnColumns() = (TextLine.make(this, font).width / half).roundToInt()

    private companion object {
        val CombiningMarks = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK)
        const val SIZE = 1000f
        const val MIN_GLYPHS = 6000

        /** 割り当て済みの文字の終わり (CJK 互換漢字補助)。書体が持つ文字は、これより前にある */
        const val MAX_CODE_POINT = 0x2FA1F
    }
}
