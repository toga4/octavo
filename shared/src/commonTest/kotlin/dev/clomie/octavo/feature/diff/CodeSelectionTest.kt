package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.diff.tabRuns
import kotlin.test.Test
import kotlin.test.assertEquals

/** 画面の文字の一部を選んだときに、元のコードの文字に戻せることを確かめる */
class CodeSelectionTest {
    @Test
    fun restoresEverySelectionOfWrappedLinesWithTabs() {
        val lines =
            listOf(
                "\tfoo(\tbar, baz)",
                "\t\tval x = compute(a, b) // 日本語のコメントが長く続く行\twith tab",
                "    \tmixed indent and a very long identifier_name_that_never_breaks_anywhere",
                "emoji 😀😀😀 and 日本語 wide\t\tchars",
                "",
                "no tab but long enough to wrap around at least twice with these columns",
            )
        for (original in lines) {
            for (columns in listOf(null, 8, 10, 17)) {
                val row = rowOf(original)
                val shown = row.toAnnotatedString(columns, showsEmphasis = false, DarkOctavoColors)
                val origins = originsOf(original, row, columns)
                assertEquals(shown.length, origins.size, "$original を $columns 文字で折り返した")
                for (start in 0..shown.length) {
                    for (end in start..shown.length) {
                        assertEquals(
                            expected(original, origins, start, end),
                            shown.subSequence(start, end).toSourceText(),
                            "$original を $columns 文字で折り返した $start 以上 $end 未満",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun restoresWholeLongLineWithoutEllipsis() {
        val original = "\t" + "a\t".repeat(2000) + "end"
        val row = rowOf(original)
        val shown = row.toAnnotatedString(columns = 40, showsEmphasis = false, DarkOctavoColors)
        val origins = originsOf(original, row, columns = 40)

        assertEquals(shown.length, origins.size)
        assertEquals(expected(original, origins, 0, shown.length), shown.toSourceText())
        assertEquals(true, shown.text.endsWith("…"))
        assertEquals(false, shown.toSourceText().contains("…"))
        // 切って見せていない所までは戻せない
        assertEquals(true, original.startsWith(shown.toSourceText()))
    }

    @Test
    fun joinsRowsWithNewline() {
        val first = rowOf("\ta").toAnnotatedString(columns = null, showsEmphasis = false, DarkOctavoColors)
        val second = rowOf("b").toAnnotatedString(columns = null, showsEmphasis = false, DarkOctavoColors)

        assertEquals("\ta\nb", listOf(first, second).toSourceText())
    }

    @Test
    fun findsTabRuns() {
        assertEquals(listOf(0..3, 5..7), "\ta\tb".tabRuns())
        assertEquals(emptyList(), "no tab".tabRuns())
    }

    private fun rowOf(original: String) =
        DiffRow.Line(DiffLine(DiffLine.Kind.Context, 1, 1, original), original.expandTabs(), emptyList(), emptyList())

    /**
     * 画面の 1 文字ごとの、元の文字の位置。足した文字は null で、タブを広げた空白は、どれもそのタブの位置になる。
     *
     * 折り返しで足した文字は [WrappedText.inserted] が示し、それを取り除くと [DiffRow.Line.shownText] に戻ることを、ここで確かめる。
     */
    private fun originsOf(
        original: String,
        row: DiffRow.Line,
        columns: Int?,
    ): List<Int?> {
        val expanded =
            buildList {
                original.forEachIndexed { index, char -> repeat(if (char == '\t') width(this) else 1) { add(index) } }
            }
        val shown = row.shownText()
        val wrapped = if (columns == null) WrappedText(shown, emptyList(), 0) else wrapLine(shown, columns)
        val inserted = wrapped.inserted.flatMap { it.toList() }.toSet()
        assertEquals(shown, wrapped.text.filterIndexed { index, _ -> index !in inserted })
        var next = 0
        return wrapped.text.indices.map { index ->
            if (index in inserted) {
                null
            } else {
                val shownIndex = next++
                expanded.getOrNull(shownIndex).takeIf { !row.isTruncated || shownIndex < shown.length - 1 }
            }
        }
    }

    private fun width(expanded: List<Int>) = 4 - expanded.size % 4

    private fun expected(
        original: String,
        origins: List<Int?>,
        start: Int,
        end: Int,
    ): String =
        origins
            .subList(start, end)
            .filterNotNull()
            .distinct()
            .joinToString("") { original[it].toString() }
}
