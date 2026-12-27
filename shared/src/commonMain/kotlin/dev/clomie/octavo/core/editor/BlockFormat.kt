package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.markdown.MarkdownBlock

/** 選んだ行を、[language] のコードブロックに入れる。[language] が null なら、言語を書かない */
internal fun EditorText.fence(language: String? = null): EditorText {
    val code = selected.trim('\n')
    val opening = "$FENCE${language.orEmpty()}\n"
    val before = if (startsLine) "" else "\n"
    val after = if (endsLine) "" else "\n"
    val start = before.length + opening.length
    return replace(selection, "$before$opening$code\n$FENCE$after", TextRange(start, start + code.length))
}

/** 見出しと 1 行だけの表を入れ、初めの見出しを選ぶ */
internal fun EditorText.table(): EditorText =
    insertBlock("| $COLUMN |  |\n| --- | --- |\n|  |  |", TextRange(2, 2 + COLUMN.length))

/** 選んだ文を折りたたみに入れ、見えている間も出る題名を選ぶ */
internal fun EditorText.details(): EditorText {
    val opening = "<details>\n<summary>"
    // 空の行が無いと、GitHub は中の文を Markdown として読まない
    return insertBlock(
        "$opening$SUMMARY</summary>\n\n${selected.trim('\n')}\n\n</details>",
        TextRange(opening.length, opening.length + SUMMARY.length),
    )
}

/** 選んだ行を、[kind] の囲みに入れる。囲みの中にいれば、種類を変える */
internal fun EditorText.alert(kind: MarkdownBlock.Alert.Kind): EditorText {
    val mark = "[!${kind.name.uppercase()}]"
    val current = currentAlert()
    if (current != null) {
        val end = current.last + 1
        val markEnd = current.first + mark.length
        // 印より前は動かさず、印の中は新しい印の終わりに移す
        val moved = { at: Int -> if (at <= current.first) at else (at - end).coerceAtLeast(0) + markEnd }
        return EditorText(text.replaceRange(current, mark), TextRange(moved(selection.start), moved(selection.end)))
    }
    val content = selected.trim('\n').lines().joinToString("\n") { "> $it" }
    val block = "> $mark\n$content"
    return insertBlock(block, TextRange(block.length))
}

/** カーソルのある囲みの、種類を書いてある範囲。囲みの中でなければ null */
private fun EditorText.currentAlert(): IntRange? {
    var end = selection.min
    while (true) {
        val start = text.lastIndexOf('\n', end - 1) + 1
        if (!text.startsWith(">", start)) return null
        val found = AlertMark.matchAt(text, start)?.groups?.get(1)
        if (found != null) return start + 2..<start + 2 + found.value.length
        if (start == 0) return null
        end = start - 1
    }
}

/** 選んだ範囲を [block] に置き換え、前後の文との間を 1 行空ける。[selection] は、[block] の中で選ぶ範囲である */
private fun EditorText.insertBlock(
    block: String,
    selection: TextRange,
): EditorText {
    val range = this.selection
    val before =
        when {
            range.min == 0 || text.startsWith("\n\n", range.min - 2) -> ""
            startsLine -> "\n"
            else -> "\n\n"
        }
    val after =
        when {
            range.max == text.length || text.startsWith("\n\n", range.max) -> ""
            endsLine -> "\n"
            else -> "\n\n"
        }
    return replace(
        range,
        "$before$block$after",
        TextRange(before.length + selection.min, before.length + selection.max),
    )
}

private val EditorText.startsLine get() = selection.min == 0 || text[selection.min - 1] == '\n'
private val EditorText.endsLine get() = selection.max == text.length || text[selection.max] == '\n'

private const val FENCE = "```"
private const val COLUMN = "Header"
private const val SUMMARY = "Details"
private val AlertMark = Regex("""> (\[!\w+])""")
