package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.design.Glyph

/** 書式のボタン。GitHub の Web と同じ順に並べる */
enum class MarkdownFormat(
    val label: String,
    val glyph: Glyph,
    private val change: (EditorText) -> EditorText,
) {
    Heading("見出し", Glyph.Heading, { it.toggleLines(HeadingMark) { "### " } }),
    Bold("太字", Glyph.Bold, { it.toggleWrap("**") }),
    Italic("斜体", Glyph.Italic, { it.toggleWrap("_") }),
    Quote("引用", Glyph.Quote, { it.toggleLines(QuoteMark) { "> " } }),
    Code("コード", Glyph.Code, { if ('\n' in it.selected) it.fence() else it.toggleWrap("`") }),
    Link("リンク", Glyph.Link, EditorText::link),
    Numbers("番号の一覧", Glyph.Numbers, { it.toggleLines(NumberMark, ItemMark) { index -> "${index + 1}. " } }),
    Bullets("箇条書き", Glyph.Bullets, { it.toggleLines(BulletMark, ItemMark) { "- " } }),
    Tasks("チェックリスト", Glyph.Tasks, { it.toggleLines(TaskMark, ItemMark) { "- [ ] " } }),
    Mention("メンション", Glyph.Mention, EditorText::startMention),
    ;

    /** 書式を付ける。既に付いていれば外す */
    fun applyTo(text: EditorText): EditorText = change(text)
}

/** 選んだ文字を [mark] で挟む。前後の空白を挟むと書式にならないため、空白は外に出す */
private fun EditorText.toggleWrap(mark: String): EditorText {
    val inner = selected.trim()
    val start = if (inner.isEmpty()) selection.min else selection.min + selected.indexOf(inner)
    val range = TextRange(start, start + inner.length)
    val outerStart = range.min - mark.length
    return when {
        inner.length >= 2 * mark.length && inner.startsWith(mark) && inner.endsWith(mark) -> {
            val bare = inner.substring(mark.length, inner.length - mark.length)
            replace(range, bare, TextRange(0, bare.length))
        }

        outerStart >= 0 && text.startsWith(mark, outerStart) && text.startsWith(mark, range.max) -> {
            replace(TextRange(outerStart, range.max + mark.length), inner, TextRange(0, inner.length))
        }

        else -> {
            replace(range, "$mark$inner$mark", TextRange(mark.length, mark.length + inner.length))
        }
    }
}

/** 複数の行を、コードの囲みに入れる */
private fun EditorText.fence(): EditorText {
    val code = selected.trim('\n')
    val before = if (selection.min == 0 || text[selection.min - 1] == '\n') "" else "\n"
    val after = if (selection.max == text.length || text[selection.max] == '\n') "" else "\n"
    val start = before.length + FENCE.length + 1
    return replace(selection, "$before$FENCE\n$code\n$FENCE$after", TextRange(start, start + code.length))
}

/** 選んだ文字をリンクにして、次に書く所を選ぶ。URL を選んでいれば、リンクの文字を書く所に移る */
private fun EditorText.link(): EditorText {
    if (Url.matches(selected)) return replace(selection, "[]($selected)", TextRange(1))
    val start = selected.length + "[](".length
    return replace(selection, "[$selected]($URL)", TextRange(start, start + URL.length))
}

/** 「@」を入れて、メンションの候補を出す。英数字の直後の「@」は、GitHub がメンションとして扱わない */
private fun EditorText.startMention(): EditorText {
    val needsSpace = selection.min > 0 && text[selection.min - 1].isMentionBoundary().not()
    return replace(TextRange(selection.min), if (needsSpace) " @" else "@")
}

/**
 * 選んだ範囲を含む行の頭に、[markOf] の印を付ける。どの行にも [mark] があれば外す。
 *
 * [replaced] に合う印は、付ける前に外す。箇条書きを番号の一覧に変えるときに、印を重ねない。
 */
private fun EditorText.toggleLines(
    mark: Regex,
    replaced: Regex = mark,
    markOf: (Int) -> String,
): EditorText {
    val start = text.lastIndexOf('\n', selection.min - 1) + 1
    val end = text.indexOf('\n', selection.max).let { if (it < 0) text.length else it }
    val lines = text.substring(start, end).lines()
    val isMarked = lines.all { it.isBlank() || mark.matchesAt(it, it.indent()) } && lines.any { it.isNotBlank() }
    var index = 0
    val changed =
        lines.map { line ->
            // 選んだ範囲の中の空の行には付けない。1 行だけなら、これから書く行である
            if (line.isBlank() && lines.size > 1) return@map line
            val indent = line.indent()
            val bare = line.drop(indent).replaceFirst(if (isMarked) mark else replaced, "")
            line.substring(0, indent) + (if (isMarked) "" else markOf(index++)) + bare
        }
    val result = changed.joinToString("\n")
    // カーソルだけなら、同じ文字の横に残す
    val cursor = (selection.max - start + changed.first().length - lines.first().length).coerceIn(0, result.length)
    return replace(
        TextRange(start, end),
        result,
        if (selection.collapsed) TextRange(cursor) else TextRange(0, result.length),
    )
}

private fun String.indent() = length - trimStart().length

/** 英数字と「_」の直後では、「@」をメンションとして扱わない。日本語の直後では扱う */
internal fun Char.isMentionBoundary() = this !in 'a'..'z' && this !in 'A'..'Z' && this !in '0'..'9' && this !in "_@"

private const val FENCE = "```"
private const val URL = "url"
private val Url = Regex("""https?://\S+""")
private val HeadingMark = Regex("""^#{1,6} """)
private val QuoteMark = Regex("""^> ?""")
private val NumberMark = Regex("""^\d+[.)] """)
private val TaskMark = Regex("""^[-*+] \[[ xX]] """)
private val BulletMark = Regex("""^[-*+] (?!\[[ xX]] )""")

/** どの種類でも、一覧の項目の印 */
private val ItemMark = Regex("""^(?:[-*+] (?:\[[ xX]] )?|\d+[.)] )""")
