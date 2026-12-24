package dev.clomie.octavo.core.diff

import dev.clomie.octavo.core.diff.DiffLine.Kind.Added
import dev.clomie.octavo.core.diff.DiffLine.Kind.Context
import dev.clomie.octavo.core.diff.DiffLine.Kind.Removed
import kotlin.test.Test
import kotlin.test.assertEquals

class PatchTest {
    @Test
    fun numbersLinesOfEachSide() {
        val hunks =
            parsePatch(
                """
                @@ -18,4 +18,5 @@ import a
                 internal fun DiffLine(
                -    softWrap: Boolean,
                +    display: LineDisplay,
                +    selected: Boolean,
                 ) {

                @@ -61 +62,2 @@
                -}
                +  }
                +}
                """.trimIndent(),
            )

        assertEquals(
            listOf(
                Hunk(
                    18,
                    18,
                    listOf(
                        DiffLine(Context, 18, 18, "internal fun DiffLine("),
                        DiffLine(Removed, 19, null, "    softWrap: Boolean,"),
                        DiffLine(Added, null, 19, "    display: LineDisplay,"),
                        DiffLine(Added, null, 20, "    selected: Boolean,"),
                        DiffLine(Context, 20, 21, ") {"),
                    ),
                ),
                Hunk(
                    61,
                    62,
                    listOf(
                        DiffLine(Removed, 61, null, "}"),
                        DiffLine(Added, null, 62, "  }"),
                        DiffLine(Added, null, 63, "}"),
                    ),
                ),
            ),
            hunks,
        )
        assertEquals(listOf(21 to 22, 62 to 64), hunks.map { it.oldEnd to it.newEnd })
    }

    @Test
    fun startsAfterPreviousLineWhenSideIsEmpty() {
        val (added) = parsePatch("@@ -0,0 +1,2 @@\n+a\n+b\n\\ No newline at end of file")
        val (removed) = parsePatch("@@ -10,1 +9,0 @@\n-a")

        assertEquals(listOf(1, 2), added.lines.map { it.newNumber })
        assertEquals(listOf("a", "b"), added.lines.map { it.text })
        assertEquals(1 to 1, added.oldStart to added.newStart)
        assertEquals(10 to 10, removed.oldStart to removed.newStart)
    }

    @Test
    fun keepsMissingNewlineAtEndOfFile() {
        val lines = parsePatch("@@ -1 +1 @@\n-a\n\\ No newline at end of file\n+a").single().lines

        assertEquals(listOf("a" to false, "a" to true), lines.map { it.text to it.hasNewline })
    }

    @Test
    fun removesCarriageReturn() {
        assertEquals(listOf("a", "b"), parsePatch("@@ -1 +1 @@\n-a\r\n+b\r").single().lines.map { it.text })
    }

    @Test
    fun keepsLinesThatLookLikeHeaders() {
        val lines = parsePatch("@@ -1,2 +1,2 @@\n--- a\n+++ b\n @@ -1 +1 @@").single().lines

        assertEquals(listOf("-- a", "++ b", "@@ -1 +1 @@"), lines.map { it.text })
    }
}
