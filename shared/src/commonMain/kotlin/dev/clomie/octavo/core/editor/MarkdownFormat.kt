package dev.clomie.octavo.core.editor

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.markdown.MarkdownBlock

/** 書式のボタン。GitHub の Web にあるボタンを同じ順に並べ、Web に無いものを、近い書式の隣に足す */
enum class MarkdownFormat(
    val label: String,
    val glyph: Glyph,
    /** 押した後に選ぶもの。1 つだけなら、選ばせずに変える */
    val options: List<FormatOption>,
) {
    Heading("見出し", Glyph.Heading, { it.toggleLines(HeadingMark) { "### " } }),
    Bold("太字", Glyph.Bold, { it.toggleWrap("**") }),
    Italic("斜体", Glyph.Italic, { it.toggleWrap("_") }),
    Quote("引用", Glyph.Quote, { it.toggleLines(QuoteMark) { "> " } }),
    Alert(
        "囲み",
        Glyph.Info,
        MarkdownBlock.Alert.Kind.entries
            .map { kind -> FormatOption(kind.name, kind) { it.alert(kind) } },
    ),
    Code("コード", Glyph.Code, { if ('\n' in it.selected) it.fence() else it.toggleWrap("`") }),
    CodeBlock(
        "コードブロック",
        Glyph.CodeBlock,
        Languages.map { language -> FormatOption(language ?: "指定なし") { it.fence(language) } },
    ),
    Link("リンク", Glyph.Link, EditorText::link),
    Numbers("番号の一覧", Glyph.Numbers, { it.toggleLines(NumberMark, ItemMark) { index -> "${index + 1}. " } }),
    Bullets("箇条書き", Glyph.Bullets, { it.toggleLines(BulletMark, ItemMark) { "- " } }),
    Tasks("チェックリスト", Glyph.Tasks, { it.toggleLines(TaskMark, ItemMark) { "- [ ] " } }),
    Outdent("字下げを浅くする", Glyph.Outdent, EditorText::outdent),
    Indent("字下げを深くする", Glyph.Indent, EditorText::indent),
    Table("表", Glyph.Table, EditorText::table),
    Details("折りたたみ", Glyph.Details, EditorText::details),
    Mention("メンション", Glyph.Mention, EditorText::startMention),
    ;

    constructor(
        label: String,
        glyph: Glyph,
        change: (EditorText) -> EditorText,
    ) : this(label, glyph, listOf(FormatOption(label, change = change)))

    /** [text] に使える。字下げは、変えられる行があるときだけ使える */
    fun canChange(text: EditorText): Boolean =
        when (this) {
            Outdent, Indent -> applyTo(text) != text
            else -> true
        }

    /** 書式を付ける。既に付いていれば外す */
    fun applyTo(
        text: EditorText,
        option: FormatOption = options.first(),
    ): EditorText = option.change(text)
}

/** 書式の種類 */
class FormatOption(
    val label: String,
    /** 囲みの種類。囲みでなければ null */
    val alert: MarkdownBlock.Alert.Kind? = null,
    internal val change: (EditorText) -> EditorText,
)

/** コードブロックで選べる言語。null は、言語を書かない */
private val Languages =
    listOf(null, "kotlin", "go", "ts", "python", "sh", "yaml", "json", "sql", "hcl", "diff", "mermaid")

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

/** 英数字と「_」の直後では、「@」をメンションとして扱わない。日本語の直後では扱う */
internal fun Char.isMentionBoundary() = this !in 'a'..'z' && this !in 'A'..'Z' && this !in '0'..'9' && this !in "_@"

private const val URL = "url"
private val Url = Regex("""https?://\S+""")
