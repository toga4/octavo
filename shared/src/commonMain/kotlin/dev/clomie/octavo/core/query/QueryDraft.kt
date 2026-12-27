package dev.clomie.octavo.core.query

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.editor.EditorText

/** 検索欄のカーソルの位置に書いている言葉。[start] 以上 [end] 未満を、選んだ候補に置き換える */
data class QueryDraft(
    val start: Int,
    val end: Int,
    /** 値を書いている条件。条件の名前か、ただの言葉を書いていれば null */
    val qualifier: Qualifier?,
    /** カーソルまでに書いた文字 */
    val word: String,
)

/** 引用符の中を書いているときは、候補を出さないため null を返す */
fun EditorText.queryDraft(): QueryDraft? {
    if (!selection.collapsed) return null
    val cursor = selection.start
    val term =
        text.toSearchTerms().firstOrNull { cursor > it.range.first && cursor <= it.range.last + 1 }
            ?: return QueryDraft(cursor, cursor, qualifier = null, word = "")
    val start = if (text[term.range.first] == '-') term.range.first + 1 else term.range.first
    val end = term.range.last + 1
    val written = text.substring(start, cursor)
    val nameEnd = if (term.qualifier == null) end else text.indexOf(':', start) + 1
    return when {
        cursor >= nameEnd && term.qualifier != null -> {
            QueryDraft(nameEnd, end, term.qualifier, text.substring(nameEnd, cursor).removePrefix("\""))
        }

        '"' in written -> {
            null
        }

        else -> {
            QueryDraft(start, nameEnd, qualifier = null, written)
        }
    }
}

/** [draft] を [suggestion] に置き換える。値なら、続きを書けるように空白を 1 つ空ける */
fun EditorText.fill(
    draft: QueryDraft,
    suggestion: Suggestion,
): EditorText {
    if (draft.qualifier == null) return replace(TextRange(draft.start, draft.end), suggestion.text)
    val value = suggestion.text.let { if (PlainValue.matches(it)) it else it.quoted() }
    val spaces = if (text.getOrNull(draft.end) == ' ') 1 else 0
    return replace(TextRange(draft.start, draft.end + spaces), "$value ")
}

/** 引用符で囲まなくても、1 つの値として読めるもの */
private val PlainValue = Regex("""[^\s"()\\]+""")
