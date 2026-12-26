package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.diff.parsePatch
import kotlin.test.Test
import kotlin.test.assertEquals

class DiffRowsTest {
    /** 100 行のファイルで、11 行目を消し、51 行目の後ろに 1 行足した差分 */
    private val file =
        fileOf(
            "@@ -8,7 +8,6 @@\n l8\n l9\n l10\n-l11\n l12\n l13\n l14\n" +
                "@@ -49,6 +48,7 @@\n l49\n l50\n l51\n+new\n l52\n l53\n l54",
        )
    private val content =
        DiffContent(
            "a.kt",
            (1..100)
                .map { "l$it" }
                .filter { it != "l11" }
                .toMutableList()
                .apply { add(50, "new") },
        )

    @Test
    fun hidesLinesOutsideHunks() {
        assertEquals(
            listOf("↕7", "l8", "l9", "l10", "-l11", "l12", "l13", "l14", "↕34") +
                listOf("l49", "l50", "l51", "+new", "l52", "l53", "l54", "↕?"),
            DiffRows(file).build().rows.labels(),
        )
    }

    @Test
    fun revealsLinesNextToHunks() {
        val rows =
            DiffRows(file).build(content, mapOf(0 to Revealed(3, 3), 1 to Revealed(2, 1), 2 to Revealed(2, 2))).rows

        assertEquals(
            listOf("↕4", "l5", "l6", "l7", "l8", "l9", "l10", "-l11", "l12", "l13", "l14") +
                listOf("l15", "l16", "↕31", "l48") +
                listOf("l49", "l50", "l51", "+new", "l52", "l53", "l54", "l55", "l56", "↕44"),
            rows.labels(),
        )
    }

    @Test
    fun numbersRevealedLinesOfBothSides() {
        val rows =
            DiffRows(file).build(content, mapOf(0 to Revealed(9, 9), 1 to Revealed(99, 99), 2 to Revealed(99, 99))).rows

        val lines = rows.filterIsInstance<DiffRow.Line>().map { it.line }
        assertEquals(rows.size, lines.size)
        assertEquals((1..100).toList(), lines.mapNotNull { it.oldNumber })
        assertEquals((1..100).toList(), lines.mapNotNull { it.newNumber })
        // 前後の行を開いても、同じ名前の行が 2 つできない
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }

    @Test
    fun hidesNothingWhenFileIsWhole() {
        assertEquals(
            listOf("+a", "+b"),
            DiffRows(fileOf("@@ -0,0 +1,2 @@\n+a\n+b", change = DiffFile.Change.Added)).build().rows.labels(),
        )
    }

    @Test
    fun endsWithoutGapWhenHunkReachesEnd() {
        assertEquals(listOf("+a", "b"), DiffRows(fileOf("@@ -1,1 +1,2 @@\n+a\n b")).build().rows.labels())
    }

    @Test
    fun readsSidesSeparatelyForSyntax() {
        val patch = "@@ -1,2 +1,3 @@\n-val a = \"\"\"b\n+val a = \"\"\"c\n+\"\"\"\n return"
        val rows = DiffRows(fileOf(patch)).build().rows.filterIsInstance<DiffRow.Line>()

        assertEquals(
            listOf(0 until 6),
            rows
                .last()
                .code.syntax
                .map { it.start until it.end },
        )
    }

    @Test
    fun countsColumnsOfShownTextOnly() {
        val long = DiffRows(fileOf("@@ -0,0 +1 @@\n+" + "a".repeat(5000), change = DiffFile.Change.Added)).build()
        val emoji =
            DiffRows(fileOf("@@ -0,0 +1 @@\n+" + "a".repeat(2999) + "😀😀", change = DiffFile.Change.Added)).build()

        // 省いた印の「…」は全角
        assertEquals(3002, long.maxColumns)
        // 切る位置が絵文字の途中でも、絵文字を割らない
        assertEquals("a".repeat(2999) + "…", (emoji.rows.single() as DiffRow.Line).code.shownText())
        assertEquals(3001, emoji.maxColumns)
    }

    @Test
    fun expandsTabsToColumns() {
        assertEquals("    a   b", "\ta\tb".expandTabs())
        assertEquals("ab  c", "ab\tc".expandTabs())
    }

    private fun List<DiffRow>.labels() =
        map { row ->
            when (row) {
                is DiffRow.Gap -> {
                    "↕${row.hidden ?: "?"}"
                }

                is DiffRow.Line -> {
                    when {
                        row.line.oldNumber == null -> "+${row.code.text}"
                        row.line.newNumber == null -> "-${row.code.text}"
                        else -> row.code.text
                    }
                }
            }
        }

    private fun fileOf(
        patch: String,
        change: DiffFile.Change = DiffFile.Change.Modified,
    ) = DiffFile(
        path = "a.kt",
        previousPath = null,
        kind = FileKind.Source,
        additions = 0,
        deletions = 0,
        change = change,
        hunks = parsePatch(patch),
    )
}
