package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmphasisTest {
    @Test
    fun marksChangedWords() {
        assertChanges(
            "    val [softWrap]: [Boolean] = [true],",
            "    val [lineDisplay]: [LineDisplay] = [LineDisplay.Wrap],",
        )
        assertChanges("return a.size", "return a.size[ + 1]")
        assertChanges("折り返し[て]表示する", "折り返し[を]表示する")
        assertChanges("foo(a, [b, ]c)", "foo(a, c)")
        // 前半のサロゲートが同じ絵文字
        assertChanges("気分は [😀] です", "気分は [😁] です")
    }

    @Test
    fun ignoresRewrittenLines() {
        assertNull(changedRanges("val a = 1", "fun load(): List<String> {"))
        assertNull(changedRanges("return nil, err", "if err := s.db.Find(ctx, &items, limit); err != nil {"))
        assertNull(changedRanges("", "a"))
        assertNull(changedRanges("a".repeat(1000), "a".repeat(1001)))
    }

    @Test
    fun pairsRemovedAndAddedLinesInOrder() {
        val lines =
            parsePatch(
                "@@ -1,4 +1,4 @@\n" +
                    " same\n-val a = 1\n-val b = 1\n+val a = 2\n+val b = 2\n+val c = 2\n same\n-left alone",
            ).single().lines

        val ranges = emphasize(lines)

        assertEquals(
            mapOf("val a = 1" to "1", "val b = 1" to "1", "val a = 2" to "2", "val b = 2" to "2"),
            ranges.entries.associate { (index, changed) ->
                lines[index].text to lines[index].text.substring(changed.single())
            },
        )
    }

    /** 変わった範囲を `[]` で囲んだ 2 行を渡す */
    private fun assertChanges(
        before: String,
        after: String,
    ) {
        val (old, new) = checkNotNull(changedRanges(before.unmarked(), after.unmarked()))
        assertEquals(before, before.unmarked().mark(old))
        assertEquals(after, after.unmarked().mark(new))
    }

    private fun String.unmarked() = replace("[", "").replace("]", "")

    private fun String.mark(ranges: List<IntRange>) =
        ranges.reversed().fold(this) { text, range ->
            text.replaceRange(range, "[${text.substring(range)}]")
        }
}
