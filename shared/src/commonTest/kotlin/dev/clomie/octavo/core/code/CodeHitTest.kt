package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.find.Highlight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodeHitTest {
    /** 同じ文字がいくつもあっても、前後の行が合う所を選ぶ */
    @Test
    fun findsByLinesAround() {
        val lines = lines("a()", "b()", "", "c()", "b()", "d()")

        assertEquals(CodeSpot(5, 0..0), lines.spotOf(hit("c()\n", "b", "()\nd()")))
    }

    /** GitHub は、長い行を途中で切る */
    @Test
    fun findsByPartOfLines() {
        val lines = lines("val first = 1", "val second = 2", "val third = 3")

        assertEquals(CodeSpot(2, 4..9), lines.spotOf(hit("first = 1\nval ", "second", " = 2\nval th")))
        assertEquals(CodeSpot(3, 4..8), lines.spotOf(hit("l ", "third", " =")))
    }

    /** 画面ではタブを空白に広げ、行の終わりの `\r` を除く */
    @Test
    fun findsInTabsAndCarriageReturns() {
        val lines = lines("func a() {", "\tb()", "}")

        assertEquals(CodeSpot(2, 4..4), lines.spotOf(hit("func a() {\r\n\t", "b", "()\r\n}\r\n")))
    }

    /** 1 行に全部を書いたファイルでは、画面に見せる分より先で見つかることがある。行は開き、無い所には印を付けない */
    @Test
    fun leavesCutTextUnmarked() {
        val line = SourceLine.readAll("a.js", listOf("a".repeat(5000) + "b")).single()
        val spot = checkNotNull(listOf(line).spotOf(hit("a", "b", "")))
        val marks = listOf(Highlight(spot.range, DarkOctavoColors.nameBackground))

        val text = line.toAnnotatedString(columns = 40, DarkOctavoColors.syntax, marks)

        assertEquals(1, spot.number)
        assertEquals(emptyList(), text.spanStyles.filter { it.item.background == DarkOctavoColors.nameBackground })
        assertTrue(text.spanStyles.all { it.end <= text.length })
    }

    /** 探した後にファイルが変わっていれば、同じ文字のある初めの行を見せる */
    @Test
    fun fallsBackToSameText() {
        val lines = lines("a()", "val b = 1", "b()")

        assertEquals(CodeSpot(2, 4..4), lines.spotOf(hit("x\n", "b", "()")))
        assertNull(lines.spotOf(hit("", "z", "")))
    }

    private fun lines(vararg lines: String) = SourceLine.readAll("a.go", lines.toList())

    private fun hit(
        before: String,
        text: String,
        after: String,
    ) = CodeHit(before + text + after, before.length, before.length + text.length)
}
