package dev.clomie.octavo.core.mention

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.editor.EditorText
import dev.clomie.octavo.core.editor.isMentionBoundary

/** 書きかけのメンション。[start] は「@」の位置、[word] はその後の文字 */
data class MentionDraft(
    val start: Int,
    val word: String,
)

/** カーソルの直前にある、書きかけのメンション。無ければ null */
fun EditorText.mentionDraft(): MentionDraft? {
    if (!selection.collapsed) return null
    val before = text.substring(0, selection.start)
    val start = before.lastIndexOf('@')
    if (start < 0 || (start > 0 && !before[start - 1].isMentionBoundary())) return null
    val word = before.substring(start + 1)
    return if (word.all { it.isLetterOrDigit() || it == '-' }) MentionDraft(start, word) else null
}

/** 書きかけのメンション [draft] を、[person] へのメンションにして、続きを書けるように空白を 1 つ空ける */
fun EditorText.mention(
    draft: MentionDraft,
    person: Person,
): EditorText {
    val end = draft.start + 1 + draft.word.length
    val spaces = if (text.getOrNull(end) == ' ') 1 else 0
    return replace(TextRange(draft.start, end + spaces), "@${person.login} ")
}
