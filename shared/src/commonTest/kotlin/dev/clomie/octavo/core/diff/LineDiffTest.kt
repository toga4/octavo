package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LineDiffTest {
    /** GitHub が返す差分と、同じ形にする */
    @Test
    fun showsNearbyLines() {
        val before = "1\n2\n3\n4\n5\n6\n7\n8\n"
        val after = "1\n2\n3\n4\nfive\n5.5\n6\n7\n8\n"

        assertEquals(
            parsePatch("@@ -2,7 +2,8 @@\n 2\n 3\n 4\n-5\n+five\n+5.5\n 6\n 7\n 8"),
            diffTexts(before, after),
        )
    }

    /** 間の行が、前後に見せる行で埋まるときは、1 つにまとめる */
    @Test
    fun joinsNearHunks() {
        val lines = (1..20).map { "$it" }
        val near = lines.map { if (it == "5" || it == "12") "x$it" else it }
        val far = lines.map { if (it == "5" || it == "13") "x$it" else it }

        assertEquals(listOf(2 to 16), rangesOf(lines, near))
        assertEquals(listOf(2 to 9, 10 to 17), rangesOf(lines, far))
    }

    private fun rangesOf(
        before: List<String>,
        after: List<String>,
    ) = diffTexts(before.joinToString("\n"), after.joinToString("\n"))?.map { it.newStart to it.newEnd }

    @Test
    fun comparesWithEmptyText() {
        assertEquals(parsePatch("@@ -0,0 +1,2 @@\n+a\n+b"), diffTexts("", "a\nb\n"))
        assertEquals(parsePatch("@@ -1,2 +0,0 @@\n-a\n-b"), diffTexts("a\nb\n", ""))
        assertEquals(emptyList(), diffTexts("", ""))
    }

    @Test
    fun showsMissingNewline() {
        assertEquals(
            parsePatch("@@ -1,2 +1,2 @@\n a\n-b\n+b\n\\ No newline at end of file"),
            diffTexts("a\nb\n", "a\nb"),
        )
    }

    /** 改行の書き方だけを変えた行も、GitHub と同じく、違う行にする */
    @Test
    fun showsChangedLineEnding() {
        assertEquals(parsePatch("@@ -1 +1 @@\n-a\r\n+a"), diffTexts("a\r\n", "a\n"))
    }

    @Test
    fun givesUpOnHugeChange() {
        assertNull(diffTexts((1..3000).joinToString("\n") { "a$it" }, (1..3000).joinToString("\n") { "b$it" }))
    }
}
