package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

class LineBreakTest {
    @Test
    fun continuesItems() {
        assertEquals("- a\n- |", "- a|".broken())
        assertEquals("  * a\n  * |", "  * a|".broken())
        assertEquals("9. a\n10. |", "9. a|".broken())
        assertEquals("1) a\n2) |", "1) a|".broken())
        assertEquals("- [x] a\n- [ ] |", "- [x] a|".broken())
        // 途中で改行したら、残りを次の項目にする
        assertEquals("- a\n- |b", "- a|b".broken())
        assertEquals("- \n- |a", "- |a".broken())
    }

    @Test
    fun continuesQuotes() {
        assertEquals("> a\n> |", "> a|".broken())
        assertEquals("> - a\n> - |", "> - a|".broken())
        assertEquals("> > a\n> > |", "> > a|".broken())
    }

    /** 中身の無い項目で改行したら、印を消して、普通の行に戻る */
    @Test
    fun endsList() {
        assertEquals("- a\n|", "- a\n- |".broken())
        assertEquals("- a\n|", "- a\n  - |".broken())
        assertEquals("1. a\n|\n後", "1. a\n2. |\n後".broken())
        assertEquals("> - a\n> |", "> - a\n> - |".broken())
        assertEquals("> a\n|", "> a\n> |".broken())
        assertEquals("- [ ] a\n|", "- [ ] a\n- [ ] |".broken())
    }

    /** 列を書いている途中で改行しても、行を割らずに次の行へ移る */
    @Test
    fun addsRowToTable() {
        val head = "| a | b |\n| --- | :-: |\n"
        val row = "| 1 | 2\\|3 |"
        for (at in listOf(3, 9, row.length)) {
            val text = EditorText("$head$row\n後", TextRange(head.length + at)).breakLine()
            assertEquals("$head$row\n|  |  |\n後", text.text)
            assertEquals(TextRange("$head$row\n| ".length), text.selection)
            // 何も書いていない行で改行したら、表を終える
            val ended = text.breakLine()
            assertEquals("$head$row\n\n後", ended.text)
            assertEquals(TextRange("$head$row\n".length), ended.selection)
        }
    }

    /** 見出しの行で改行しても、区切りの行との間に行を足さない */
    @Test
    fun leavesTableHeading() {
        val text = EditorText("| a |\n| --- |", TextRange(5)).breakLine()

        assertEquals("| a |\n\n| --- |", text.text)
    }

    @Test
    fun leavesOtherLines() {
        // GitHub は、10 桁以上の番号を一覧として読まない
        for (line in listOf("文", "-a", "**太字**", "---", "1.5 倍", "  字下げ", "12345678901. a")) {
            assertEquals("$line\n|", "$line|".broken(), line)
        }
        // コードの中の「- 」は、一覧ではない
        assertEquals("```\n- a\n|", "```\n- a|".broken())
        assertEquals("```\na\n```\n- a\n- |", "```\na\n```\n- a|".broken())
    }

    private fun String.broken() = editorText(this).breakLine().show()

    /** 入力欄が改行を入れた後に、続きの印を付ける */
    private fun EditorText.breakLine(): EditorText {
        val broken = replace(selection, "\n")
        return broken.continueLine() ?: broken
    }
}
