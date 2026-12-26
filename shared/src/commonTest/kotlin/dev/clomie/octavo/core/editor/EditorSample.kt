package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange

/** 入力欄の文の見本。[sample] の中の `|` でカーソルを、無ければ初めの `<` と終わりの `>` で選んだ範囲を表す */
fun editorText(sample: String): EditorText {
    val cursor = sample.indexOf('|')
    if (cursor >= 0) return EditorText(sample.removeRange(cursor, cursor + 1), TextRange(cursor))
    // 引用の印と区別するため、最初の「<」と最後の「>」だけを範囲として読む
    val start = sample.indexOf('<')
    val end = sample.lastIndexOf('>')
    return EditorText(sample.removeRange(end, end + 1).removeRange(start, start + 1), TextRange(start, end - 1))
}

/** [editorText] と同じ書き方で表す */
fun EditorText.show(): String {
    if (selection.collapsed) return text.replaceRange(selection.start, selection.start, "|")
    return text.replaceRange(selection.max, selection.max, ">").replaceRange(selection.min, selection.min, "<")
}
