package dev.clomie.octavo.core.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LineFormatTest {
    /** 番号の項目の中に入れるには、番号の幅だけ下げないと、GitHub は入れ子として読まない */
    @Test
    fun movesIntoItemAbove() {
        assertEquals("- a\n  - |b", "- a\n- |b".indented())
        assertEquals("1. a\n   - |b", "1. a\n- |b".indented())
        assertEquals("10. a\n    - |b", "10. a\n- |b".indented())
        assertEquals("- [ ] a\n  - [ ] |b", "- [ ] a\n- [ ] |b".indented())
        assertEquals("- a\n<  - b\n  - c>", "- a\n<- b\n- c>".indented())
        assertEquals("- a\n  - b\n    - |c", "- a\n  - b\n  - |c".indented())
    }

    @Test
    fun movesOutToParent() {
        assertEquals("1. a\n- |b", "1. a\n   - |b".outdented())
        assertEquals("- a\n  - b\n  - |c", "- a\n  - b\n    - |c".outdented())
        assertEquals("<- a\n  - b>", "<  - a\n    - b>".outdented())
    }

    /** 移った先の項目の続きの番号にする */
    @Test
    fun numbersItemsAgain() {
        assertEquals("1. a\n   1. |b", "1. a\n2. |b".indented())
        assertEquals("1. a\n   1. b\n   2. |c", "1. a\n   1. b\n2. |c".indented())
        assertEquals("1. a\n   1. b\n2. |c", "1. a\n   1. b\n   2. |c".outdented())
        assertEquals("1. a\n<   1. b\n   2. c>", "1. a\n<2. b\n3. c>".indented())
    }

    @Test
    fun tellsWhetherIndentCanChange() {
        assertTrue(MarkdownFormat.Indent.canChange(editorText("- a\n- |b")))
        // 親になる項目が無ければ、下げても入れ子にならない
        assertFalse(MarkdownFormat.Indent.canChange(editorText("- |a")))
        assertFalse(MarkdownFormat.Indent.canChange(editorText("- a\n  - |b")))
        assertFalse(MarkdownFormat.Indent.canChange(editorText("文|")))
        assertFalse(MarkdownFormat.Outdent.canChange(editorText("- |a")))
        assertTrue(MarkdownFormat.Outdent.canChange(editorText("  - |a")))
    }

    private fun String.indented() = editorText(this).indent().show()

    private fun String.outdented() = editorText(this).outdent().show()
}
