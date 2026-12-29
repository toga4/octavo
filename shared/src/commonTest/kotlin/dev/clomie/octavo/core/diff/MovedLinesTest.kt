package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals

class MovedLinesTest {
    /** クラスの中に移すと字下げが変わる。閉じ括弧も、続きの行なら一緒に移したとみなす */
    @Test
    fun findsBlockInOtherFile() {
        val from = "@@ -1,5 +1,1 @@\n a\n-fun load(id: Long): Item {\n-    return api.load(id)\n-\n-}"
        val to =
            "@@ -0,0 +1,6 @@\n+class Store {\n+    fun load(id: Long): Item {\n" +
                "+        return api.load(id)\n+\n+    }\n+}"

        assertEquals(
            listOf(MovedLines(removed = setOf(2, 3, 4, 5)), MovedLines(added = setOf(2, 3, 4, 5))),
            find(from, to),
        )
    }

    /** 移したときに一緒に変えた行だけが残る */
    @Test
    fun leavesChangedLine() {
        val from = "@@ -1,3 +0,0 @@\n-val first = readFirstItem()\n-val limit = 10\n-val second = readSecondItem()"
        val to = "@@ -0,0 +1,3 @@\n+val first = readFirstItem()\n+val limit = 20\n+val second = readSecondItem()"

        assertEquals(listOf(MovedLines(removed = setOf(1, 3)), MovedLines(added = setOf(1, 3))), find(from, to))
    }

    /** 同じ短い行は、別の所にもたまたまある */
    @Test
    fun ignoresShortLines() {
        val patch = "@@ -1,2 +1,1 @@\n-    return null\n-}\n a\n@@ -9,1 +8,3 @@\n b\n+    return null\n+}"

        assertEquals(listOf(MovedLines()), find(patch))
    }

    /** 1 か所から消した行を 2 か所に足したら、片方は増えた行である */
    @Test
    fun leavesCopy() {
        val line = "val first = readFirstItem()"
        val patch = "@@ -1,1 +0,0 @@\n-$line\n@@ -5,1 +4,3 @@\n+$line\n x\n+$line"

        assertEquals(listOf(MovedLines(removed = setOf(1), added = setOf(4))), find(patch))
    }

    /** 足した側に続きの空行が無くても、消した側の空行だけを色付きで残さない */
    @Test
    fun includesBlankLineAround() {
        val line = "val first = readFirstItem()"
        val patch = "@@ -1,2 +0,0 @@\n-$line\n-\n@@ -9,1 +7,2 @@\n b\n+$line"

        assertEquals(listOf(MovedLines(removed = setOf(1, 2), added = setOf(8))), find(patch))
    }

    /** 初めの行がどこにでもあっても、後ろの行から見つけて、上に広げる */
    @Test
    fun startsFromRareLine() {
        val common = List(60) { "@Test" }.joinToString("\n") { "+$it" }
        val from = "@@ -1,2 +0,0 @@\n-@Test\n-fun findsBlockInOtherFile() = check()"
        val to = "@@ -0,0 +1,61 @@\n$common\n+fun findsBlockInOtherFile() = check()"

        assertEquals(listOf(MovedLines(removed = setOf(1, 2)), MovedLines(added = setOf(60, 61))), find(from, to))
    }

    private fun find(vararg patches: String) = findMovedLines(patches.map(::parsePatch))
}
