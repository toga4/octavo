package dev.clomie.octavo.core.editor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals

/** 文の中の `<` と `>` で選んだ範囲を、`|` でカーソルを表す */
class MarkdownFormatTest {
    @Test
    fun wrapsAndUnwraps() {
        assertEquals("これは**<重要>**です", "これは<重要>です".apply(MarkdownFormat.Bold))
        assertEquals("これは<重要>です", "これは**<重要>**です".apply(MarkdownFormat.Bold))
        assertEquals("これは<重要>です", "これは<**重要**>です".apply(MarkdownFormat.Bold))
        assertEquals("**|**", "|".apply(MarkdownFormat.Bold))
        assertEquals("|", "**|**".apply(MarkdownFormat.Bold))
        assertEquals("_<a>_", "<a>".apply(MarkdownFormat.Italic))
        assertEquals("`<val a>`", "<val a>".apply(MarkdownFormat.Code))
    }

    /** `**重要 **` のように空白を挟むと、GitHub は太字にしない */
    @Test
    fun leavesSpacesOutsideOfMark() {
        assertEquals("a **<b>** c", "a< b >c".apply(MarkdownFormat.Bold))
    }

    @Test
    fun fencesSeveralLines() {
        assertEquals(
            "前\n```\n<val a = 1\nval b = 2>\n```\n後",
            "前\n<val a = 1\nval b = 2>\n後".apply(MarkdownFormat.Code),
        )
        assertEquals("前\n```\n<a\nb>\n```\n後", "前<a\nb>後".apply(MarkdownFormat.Code))
    }

    @Test
    fun linksText() {
        assertEquals("[ここ](<url>)を見る", "<ここ>を見る".apply(MarkdownFormat.Link))
        assertEquals("[](<url>)", "|".apply(MarkdownFormat.Link))
        assertEquals("[|](https://example.com)", "<https://example.com>".apply(MarkdownFormat.Link))
    }

    @Test
    fun togglesEveryLine() {
        assertEquals("<- a\n- b>", "<a\nb>".apply(MarkdownFormat.Bullets))
        assertEquals("<a\nb>", "<- a\n- b>".apply(MarkdownFormat.Bullets))
        // 一部の行にだけ付いていれば、そろえる
        assertEquals("<- a\n- b>", "<- a\nb>".apply(MarkdownFormat.Bullets))
        // 選んだ範囲が行の途中でも、行の頭に付ける
        assertEquals("x\n<> あい\n> う>\ny", "x\nあ<い\nう>\ny".apply(MarkdownFormat.Quote))
        // 空の行には付けず、番号も進めない
        assertEquals("<1. a\n\n2. b>", "<a\n\nb>".apply(MarkdownFormat.Numbers))
        assertEquals("  - |a", "  |a".apply(MarkdownFormat.Bullets))
    }

    @Test
    fun keepsCursorBesideSameCharacter() {
        assertEquals("### 見出|し", "見出|し".apply(MarkdownFormat.Heading))
        assertEquals("見出|し", "### 見出|し".apply(MarkdownFormat.Heading))
        assertEquals("a\n- [ ] |", "a\n|".apply(MarkdownFormat.Tasks))
        assertEquals("|見出し", "#|## 見出し".apply(MarkdownFormat.Heading))
    }

    /** 別の種類の一覧に変えるときは、印を重ねない */
    @Test
    fun convertsBetweenLists() {
        assertEquals("<1. a\n2. b>", "<- a\n- [x] b>".apply(MarkdownFormat.Numbers))
        assertEquals("<- [ ] a\n- [ ] b>", "<1. a\n2. b>".apply(MarkdownFormat.Tasks))
        assertEquals("<- a>", "<- [ ] a>".apply(MarkdownFormat.Bullets))
        assertEquals("<a>", "<- [x] a>".apply(MarkdownFormat.Tasks))
    }

    @Test
    fun startsMention() {
        assertEquals("確認して@|", "確認して|".apply(MarkdownFormat.Mention))
        assertEquals("cc @|", "cc|".apply(MarkdownFormat.Mention))
        assertEquals("cc @|", "cc |".apply(MarkdownFormat.Mention))
        assertEquals("@|a", "|a".apply(MarkdownFormat.Mention))
    }

    @Test
    fun changesFieldAndSelection() {
        val field = TextFieldState("aa bb aa", TextRange(3, 5))

        field.change(MarkdownFormat.Bold::applyTo)
        assertEquals("aa **<bb>** aa", field.content.show())
        field.change(MarkdownFormat.Bold::applyTo)
        assertEquals("aa <bb> aa", field.content.show())
        field.undoState.undo()
        assertEquals("aa **bb** aa", field.text.toString())
    }

    private fun String.apply(format: MarkdownFormat): String {
        val cursor = indexOf('|')
        // 引用の印と区別するため、最初の「<」と最後の「>」だけを範囲として読む
        val text =
            if (cursor >= 0) {
                EditorText(removeRange(cursor, cursor + 1), TextRange(cursor))
            } else {
                val start = indexOf('<')
                val end = lastIndexOf('>')
                EditorText(removeRange(end, end + 1).removeRange(start, start + 1), TextRange(start, end - 1))
            }
        return format.applyTo(text).show()
    }

    private fun EditorText.show(): String {
        if (selection.collapsed) return text.replaceRange(selection.start, selection.start, "|")
        return text.replaceRange(selection.max, selection.max, ">").replaceRange(selection.min, selection.min, "<")
    }
}
