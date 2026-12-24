package dev.clomie.octavo.feature.diff

import kotlin.test.Test
import kotlin.test.assertEquals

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
}
