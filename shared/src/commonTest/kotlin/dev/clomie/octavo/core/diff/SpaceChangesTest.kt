package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SpaceChangesTest {
    /** if で囲んだ行は、変更後の文で 1 回だけ並ぶ */
    @Test
    fun joinsIndentedLines() {
        val hunks =
            parsePatch("@@ -4,6 +4,8 @@\n a\n-b(1)\n-c\n+if (x) {\n+    b( 1 )\n+    c\n+}\n d\n e\n f")

        assertEquals(
            listOf(
                " 4-4 a",
                "+ -5 if (x) {",
                " 5-6     b( 1 )",
                " 6-7     c",
                "+ -8 }",
                " 7-9 d",
                " 8-10 e",
                " 9-11 f",
            ),
            hunks
                .withoutSpaceChanges()
                .single()
                .lines
                .map { it.shown() },
        )
    }

    /** 変えた行から離れた行は省き、残した所の行番号を合わせる */
    @Test
    fun splitsDistantChanges() {
        val same = (1..9).toList()
        val patch =
            "@@ -10,11 +20,11 @@\n-old\n" + same.joinToString("") { "-l$it\n" } + "-last\n+new\n" +
                same.joinToString("") { "+  l$it\n" } + "+end"

        val hunks = parsePatch(patch).withoutSpaceChanges()

        assertEquals(listOf(10 to 20, 17 to 27), hunks.map { it.oldStart to it.newStart })
        assertEquals(
            listOf("-10- old", "+ -20 new", " 11-21   l1", " 12-22   l2", " 13-23   l3"),
            hunks.first().lines.map { it.shown() },
        )
        assertEquals(
            listOf(" 17-27   l7", " 18-28   l8", " 19-29   l9", "-20- last", "+ -30 end"),
            hunks.last().lines.map { it.shown() },
        )
    }

    @Test
    fun dropsHunkOfSpaces() {
        val hunks = parsePatch("@@ -1,2 +1,2 @@\n-a\n+a \n b\n@@ -9 +9 @@\n-c\n+d")

        assertEquals(listOf(hunks[1]), hunks.withoutSpaceChanges())
        assertEquals(emptyList(), hunks.take(1).withoutSpaceChanges())
    }

    /** 隠す行が無ければ、作り直さない。最後の改行だけの違いは、空白の違いとみなさない */
    @Test
    fun keepsOtherChanges() {
        val hunks = parsePatch("@@ -1,2 +1,3 @@\n a\n-b\n+c\n+d")
        val newline = parsePatch("@@ -1 +1 @@\n-a\n\\ No newline at end of file\n+a")

        assertSame(hunks, hunks.withoutSpaceChanges())
        assertSame(newline, newline.withoutSpaceChanges())
    }

    private fun DiffLine.shown(): String {
        val sign =
            when (kind) {
                DiffLine.Kind.Context -> " "
                DiffLine.Kind.Added -> "+ "
                DiffLine.Kind.Removed -> "-"
            }
        return "$sign${oldNumber ?: ""}-${newNumber ?: ""} $text"
    }
}
