package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.toLines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LineEditTest {
    @Test
    fun replacesLines() {
        assertEquals("a\nB\nB2\nd\n", "a\nb\nc\nd\n".replaceLines(LineRange(2, 3), listOf("B", "B2")))
        assertEquals("a\nb\nc\nD\n", "a\nb\nc\nd\n".replaceLines(LineRange(4), listOf("D")))
    }

    /** 最後の改行が無いファイルに、改行を足さない */
    @Test
    fun keepsMissingLastLineBreak() {
        assertEquals("a\nB", "a\nb".replaceLines(LineRange(2), listOf("B")))
        assertEquals("A\nb", "a\nb".replaceLines(LineRange(1), listOf("A")))
        assertEquals("A", "".replaceLines(LineRange(1), listOf("A")))
    }

    /** 置き換えた行の改行は、元の行に合わせる。改行の混ざったファイルでも、ほかの行を変えない */
    @Test
    fun keepsLineBreaks() {
        assertEquals("a\r\nB\r\nC\r\n", "a\r\nb\r\n".replaceLines(LineRange(2), listOf("B", "C")))
        assertEquals("a\r\nB\r\nC", "a\r\nb".replaceLines(LineRange(2), listOf("B", "C")))
        assertEquals("a\r\nB\nc\r\n", "a\r\nb\nc\r\n".replaceLines(LineRange(2), listOf("B")))
    }

    @Test
    fun findsLinesIgnoringSpaces() {
        val text = "a\r\n\tb  c\r\n\r\nd"

        assertTrue(text.hasLines(LineRange(2, 3), " b c\n\n"))
        assertFalse(text.hasLines(LineRange(1, 2), "b c"))
        assertFalse(text.hasLines(LineRange(4, 5), "e"))
        assertTrue(text.hasLines(LineRange(5), ""))
    }

    @Test
    fun removesLines() {
        assertEquals("a\nd\n", "a\nb\nc\nd\n".replaceLines(LineRange(2, 3), emptyList()))
        assertEquals("a\n", "a\nb".replaceLines(LineRange(2), emptyList()))
        assertEquals("", "a\n".replaceLines(LineRange(1), emptyList()))
        assertEquals("a\n\n", "a\nb\n".replaceLines(LineRange(2), listOf("")))
    }

    /** 画面に見せる行の番号と、同じ数え方をする。どの行も、同じ内容に置き換えると、元のファイルのままになる */
    @Test
    fun countsLinesAsShown() {
        for (text in listOf("", "\n", "a", "a\n", "a\n\n", "\n\na", "a\r\n\r\nb\r\n", "\uFEFFa\nb\n")) {
            text.toLines().forEachIndexed { index, line ->
                assertEquals(text, text.replaceLines(LineRange(index + 1), listOf(line)))
            }
            assertEquals(text, text.replaceLines(LineRange(1, text.toLines().size), text.toLines()))
        }
    }
}
