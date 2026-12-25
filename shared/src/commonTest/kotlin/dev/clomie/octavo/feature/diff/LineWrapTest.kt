package dev.clomie.octavo.feature.diff

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LineWrapTest {
    @Test
    fun keepsLineThatFits() {
        assertEquals("    return a", wrapLine("    return a", columns = 12).text)
        assertEquals("", wrapLine("", columns = 12).text)
    }

    @Test
    fun indentsRestDeeper() {
        assertEquals("  val name = \n    load(value)", wrapLine("  val name = load(value)", columns = 16).text)
    }

    @Test
    fun breaksLongNames() {
        assertEquals(
            "a = entries.\n  getOrElse(\n  index)",
            wrapLine("a = entries.getOrElse(index)", columns = 14).text,
        )
        assertEquals("abcdefghij\n  klmnopqr\n  stu", wrapLine("abcdefghijklmnopqrstu", columns = 10).text)
    }

    @Test
    fun countsWideCharactersAsTwo() {
        assertEquals("折り返し表\n  示を直す", wrapLine("折り返し表示を直す", columns = 10).text)
    }

    @Test
    fun breaksBetweenWideCharacters() {
        assertEquals("// 幅は 2 文字\n  深く", wrapLine("// 幅は 2 文字深く", columns = 14).text)
        assertEquals("行を折\n  る。次", wrapLine("行を折る。次", columns = 8).text)
    }

    @Test
    fun leavesRoomForDeeplyIndentedLines() {
        val wrapped = wrapLine(" ".repeat(18) + "abcdefghijkl", columns = 20)

        assertEquals(" ".repeat(18) + "ab\n" + " ".repeat(10) + "cdefghijkl", wrapped.text)
    }

    @Test
    fun movesRangesWithText() {
        val source = "  val name = load(value)"
        val wrapped = wrapLine(source, columns = 16)

        fun texts(range: IntRange) = wrapped.ranges(range.first, range.last + 1).map { wrapped.text.substring(it) }

        assertEquals(listOf("val"), texts(2..4))
        assertEquals(listOf("load"), texts(13..16))
        assertEquals(listOf("name = ", "load"), texts(6..16))
    }

    @Test
    fun doesNotBreakInsideSurrogatePair() {
        assertEquals("abcdefgh😀\n  😀😀", wrapLine("abcdefgh😀😀😀", columns = 10).text)
        assertEquals("𠮷𠮷𠮷𠮷\n  𠮷𠮷", wrapLine("𠮷𠮷𠮷𠮷𠮷𠮷", columns = 8).text)

        val random = Random(1)
        val pieces = listOf("a", "b", " ", "𠮷", "😀", "漢", "é", "e\u0301", ".")
        repeat(500) { _ ->
            val source = (1..random.nextInt(1, 60)).joinToString("") { pieces.random(random) }
            val wrapped = wrapLine(source, columns = random.nextInt(8, 30))

            assertTrue(wrapped.text.hasOnlyWholePairs(), "$source を折り返すと、サロゲートペアが割れる")
            assertEquals(
                source.filter { it != ' ' },
                wrapped.text.filter { it != ' ' && it != '\n' },
                "$source の文字が変わる",
            )
        }
    }

    @Test
    fun keepsCombiningMarkWithItsLetter() {
        // 合わせて全角の「é」になり、9 桁に収まらない。「e」とアクセントの間では折り返さない
        assertEquals("abcdefgh\n  e\u0301f", wrapLine("abcdefghe\u0301f", columns = 9).text)
    }

    @Test
    fun countsColumnsOfCharactersInFont() {
        assertEquals(11, "fun a() -> ".columns())
        assertEquals(4, "あ漢".columns())
        // 書体が全角で描く記号と、アクセント付きの文字
        assertEquals(16, "…—’─│≠×é".columns())
        // 結合文字は、前の文字と合わせて全角の「é」になる
        assertEquals("é".columns(), "e\u0301".columns())
        // 補助平面の文字は、1 文字として数える
        assertEquals(2, "𠮷".columns())
        assertEquals(6, "𠮷😀漢".columns())
        // 書体に無く、代わりの書体で描く文字は全角と数える
        assertEquals(8, "→✓■①".columns())
    }

    private fun String.hasOnlyWholePairs() =
        indices.all { index ->
            val char = this[index]
            when {
                char.isHighSurrogate() -> index + 1 < length && this[index + 1].isLowSurrogate()
                char.isLowSurrogate() -> index > 0 && this[index - 1].isHighSurrogate()
                else -> true
            }
        }
}
