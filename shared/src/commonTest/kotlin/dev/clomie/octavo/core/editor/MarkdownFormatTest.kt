package dev.clomie.octavo.core.editor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
    fun fencesWithLanguage() {
        val go = MarkdownFormat.CodeBlock.options.single { it.label == "go" }

        assertEquals("```go\n|\n```", go.change(editorText("|")).show())
        assertEquals("前\n```go\n<a>\n```", go.change(editorText("前\n<a>")).show())
        assertEquals("```\n|\n```", "|".apply(MarkdownFormat.CodeBlock))
    }

    /** 前後の文に続けて書くと、GitHub は表や折りたたみとして読まない */
    @Test
    fun separatesBlocksFromText() {
        val table = "| <Header> |  |\n| --- | --- |\n|  |  |"
        assertEquals(table, "|".apply(MarkdownFormat.Table))
        assertEquals("前\n\n$table\n\n後", "前|後".apply(MarkdownFormat.Table))
        assertEquals("前\n\n$table\n\n後", "前\n|\n後".apply(MarkdownFormat.Table))
        assertEquals("前\n\n$table\n\n後", "前\n\n|\n\n後".apply(MarkdownFormat.Table))
        assertEquals(
            "<details>\n<summary><Details></summary>\n\na\nb\n\n</details>",
            "<a\nb>".apply(MarkdownFormat.Details),
        )
    }

    @Test
    fun makesAlert() {
        assertEquals("> [!NOTE]\n> |", "|".apply(MarkdownFormat.Alert))
        assertEquals("> [!NOTE]\n> a\n> b|", "<a\nb>".apply(MarkdownFormat.Alert))
        val warning = MarkdownFormat.Alert.options.single { it.label == "Warning" }
        // 囲みの中では、囲みを重ねずに種類を変える
        assertEquals("前\n\n> [!WARNING]\n> a|b", warning.change(editorText("前\n\n> [!TIP]\n> a|b")).show())
        assertEquals("> [!WARNING]\n> 引用|", warning.change(editorText("<引用>")).show())
    }

    /** 種類の文字の長さが変わっても、カーソルを同じ文の横に残す */
    @Test
    fun keepsCursorWhenKindChanges() {
        val note = MarkdownFormat.Alert.options.single { it.label == "Note" }

        assertEquals("|> [!NOTE]\n> a", note.change(editorText("|> [!IMPORTANT]\n> a")).show())
        assertEquals("> [!NOTE]|\n> a", note.change(editorText("> [!IMPOR|TANT]\n> a")).show())
        assertEquals("> [!NOTE]\n> |a", note.change(editorText("> [!IMPORTANT]\n> |a")).show())
        val selected = EditorText("> [!IMPORTANT]\n> a", TextRange(0, 18))
        assertEquals(TextRange(0, 13), note.change(selected).selection)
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

    /** 行の途中にある、印と同じ文字は消さない */
    @Test
    fun changesOnlyHeadOfLine() {
        assertEquals("- a - b|", "a - b|".apply(MarkdownFormat.Bullets))
        assertEquals("a - b|", "- a - b|".apply(MarkdownFormat.Bullets))
        assertEquals("### C# 1. a|", "C# 1. a|".apply(MarkdownFormat.Heading))
        assertEquals("1. x > y - z|", "x > y - z|".apply(MarkdownFormat.Numbers))
        assertEquals("> x > y|", "x > y|".apply(MarkdownFormat.Quote))
        assertEquals("  a - b|", "  - a - b|".apply(MarkdownFormat.Bullets))
    }

    /** 別の種類の一覧に変えるときは、印を重ねない */
    @Test
    fun convertsBetweenLists() {
        assertEquals("<1. a\n2. b>", "<- a\n- [x] b>".apply(MarkdownFormat.Numbers))
        assertEquals("<- [ ] a\n- [ ] b>", "<1. a\n2. b>".apply(MarkdownFormat.Tasks))
        assertEquals("<- a>", "<- [ ] a>".apply(MarkdownFormat.Bullets))
        assertEquals("<a>", "<- [x] a>".apply(MarkdownFormat.Tasks))
    }

    /** どこを選んでいても落ちず、選ぶ範囲が文の外に出ない */
    @Test
    fun acceptsAnySelection() {
        val text = "> [!IMPORTANT]\n> a\n\n1. b\n   - [ ] c\n\n| d |\n| --- |\n| e |\n```\nf\n```\n"
        val selections = (0..text.length).flatMap { start -> (start..text.length).map { TextRange(start, it) } }
        for (selection in selections) {
            val before = EditorText(text, selection)
            val changed = MarkdownFormat.entries.flatMap { format -> format.options.map { format.applyTo(before, it) } }
            for (after in changed + listOfNotNull(before.continueLine())) {
                assertTrue(after.selection.max <= after.text.length, "$selection $after")
            }
        }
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

    private fun String.apply(format: MarkdownFormat) = format.applyTo(editorText(this)).show()
}
