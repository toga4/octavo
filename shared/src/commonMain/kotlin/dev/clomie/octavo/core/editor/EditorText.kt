package dev.clomie.octavo.core.editor

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange

/** 入力欄の文と、選んだ範囲。範囲が空なら、カーソルの位置 */
data class EditorText(
    val text: String,
    val selection: TextRange,
) {
    val selected: String get() = text.substring(selection.min, selection.max)

    /** [range] を [replacement] に置き換え、置き換えた文の先頭から [selection] の範囲を選ぶ */
    fun replace(
        range: TextRange,
        replacement: String,
        selection: TextRange = TextRange(replacement.length),
    ) = EditorText(
        text.replaceRange(range.min, range.max, replacement),
        TextRange(range.min + selection.min, range.min + selection.max),
    )
}

val TextFieldState.content: EditorText get() = EditorText(text.toString(), selection)

/** [transform] で文を変える。元に戻す操作の単位を小さく保つため、変わった所だけを置き換える */
fun TextFieldState.change(transform: (EditorText) -> EditorText) {
    val before = text.toString()
    val after = transform(content)
    val start = before.commonPrefixWith(after.text).length
    val end = before.drop(start).commonSuffixWith(after.text.drop(start)).length
    edit {
        replace(start, before.length - end, after.text.substring(start, after.text.length - end))
        selection = after.selection
    }
}
