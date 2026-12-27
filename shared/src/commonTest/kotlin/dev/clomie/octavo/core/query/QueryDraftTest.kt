package dev.clomie.octavo.core.query

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.editor.EditorText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 文の中の `|` は、カーソルの位置を表す */
class QueryDraftTest {
    @Test
    fun readsWordAtCursor() {
        assertEquals(null to "", draft("|"))
        assertEquals(null to "au", draft("a au|"))
        assertEquals(null to "la", draft("-la|"))
        assertEquals(Qualifier.Author to "", draft("author:|"))
        assertEquals(Qualifier.Label to "good fi", draft("(a OR label:\"good fi|"))
        // 名前を書き直している
        assertEquals(null to "auth", draft("auth|or:hana-k"))
    }

    /** 引用符の中は、書いたとおりに探す文字である */
    @Test
    fun offersNothingInQuotes() {
        assertNull("\"is:op|".toEditorText().queryDraft())
        assertNull(EditorText("is:open", TextRange(0, 3)).queryDraft())
    }

    /** 名前を選んだら値を続けて書き、値を選んだら次の言葉を書けるようにする */
    @Test
    fun fillsNameAndValue() {
        assertEquals("a author:|", fill("a au|", "author:"))
        assertEquals("-label:| b", fill("-la| b", "label:"))
        assertEquals("author:hana-k |b", fill("author:ha| b", "hana-k"))
        assertEquals("author:hana-k |", fill("auth|or:hana-k", "author:").let { fill(it, "hana-k") })
    }

    @Test
    fun quotesValueWithSpace() {
        assertEquals("label:\"good first issue\" |", fill("label:\"goo|", "good first issue"))
        assertEquals("language:C++ |", fill("language:|", "C++"))
        assertEquals("created:>=2026-01-01 |", fill("created:|", ">=2026-01-01"))
    }

    private fun draft(text: String) = text.toEditorText().queryDraft()?.let { it.qualifier to it.word }

    private fun fill(
        text: String,
        value: String,
    ): String {
        val editor = text.toEditorText()
        val filled = editor.fill(checkNotNull(editor.queryDraft()), Suggestion(value))
        return filled.text.replaceRange(filled.selection.min, filled.selection.min, "|")
    }

    private fun String.toEditorText() = EditorText(replace("|", ""), TextRange(indexOf('|')))
}
