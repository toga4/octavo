package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.diff.tabWidthAt
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine.Change

/** `pre` のコードを読む。[language] が diff なら、足した行と消した行を見分ける */
internal fun readCode(
    pre: HtmlNode.Element,
    language: String? = null,
): MarkdownBlock.Code {
    val source = pre.text.removeSuffix("\n")
    val lines = readCodeLines(pre.children)
    // 最後の改行の後ろに、空の行を作らない
    val shown = if (lines.size > 1 && lines.last().isEmpty()) lines.dropLast(1) else lines
    return MarkdownBlock.Code(
        lines = shown.map { CodeLine(it, change = if (language == "diff") it.change() else null) },
        source = source,
    )
}

/** 言語が分かるコード。クラスの `highlight-source-<言語>` に、言語の名前がある */
internal fun readHighlight(element: HtmlNode.Element): List<MarkdownBlock>? {
    val pre = element.find { it.tag == "pre" } ?: return null
    val language =
        element.attributes["class"]
            .orEmpty()
            .split(' ')
            .firstOrNull { it.startsWith(LANGUAGE_CLASS) }
            ?.removePrefix(LANGUAGE_CLASS)
    return listOf(readCode(pre, language))
}

private fun List<MarkdownSpan>.change(): Change? =
    when (firstOrNull()?.text?.first()) {
        '+' -> Change.Added
        '-' -> Change.Removed
        else -> null
    }

/** レビューのコメントの、変更の提案。消す行と足す行の表になっている */
internal fun readSuggestion(element: HtmlNode.Element): MarkdownBlock {
    val lines =
        element.findAll("td").mapNotNull { cell ->
            val (change, sign) =
                when {
                    cell.hasClass("blob-code-addition") -> Change.Added to "+"
                    cell.hasClass("blob-code-deletion") -> Change.Removed to "-"
                    else -> return@mapNotNull null
                }
            CodeLine((listOf(MarkdownSpan(sign)) + readCodeLines(cell.children).flatten()).joined(), change)
        }
    val suggestion =
        MarkdownBlock.Suggestion(
            before = element.textOfLines("blob-code-deletion"),
            after = element.textOfLines("blob-code-addition"),
        )
    return MarkdownBlock.Code(
        lines,
        source = suggestion.after,
        suggestion = suggestion.takeIf { it.before != it.after },
    )
}

private fun HtmlNode.Element.textOfLines(kind: String): String =
    findAll("td").filter { it.hasClass(kind) }.joinToString("\n") { it.text }

/** リンク先のコードの埋め込み。見出しにファイルの名前へのリンクがあり、行を表に並べている */
internal fun readEmbeddedCode(element: HtmlNode.Element): List<MarkdownBlock>? {
    val table = element.find { it.tag == "table" && it.hasClass("js-file-line-container") } ?: return null
    val rows =
        table.findAll("tr").mapNotNull { row ->
            val code = row.find { it.hasClass("blob-code") } ?: return@mapNotNull null
            row
                .find { it.hasClass("blob-num") }
                ?.attributes
                ?.get("data-line-number")
                ?.toIntOrNull() to code
        }
    return listOf(
        MarkdownBlock.Code(
            lines =
                rows.map { (number, code) ->
                    // GitHub は、行の前後に空白を 1 つずつ足す
                    CodeLine(readCodeLines(code.children).flatten().withoutPadding(), number = number)
                },
            source = rows.joinToString("\n") { (_, code) -> code.text.removeSurrounding(" ") },
            title = readSpans(listOfNotNull(element.find { it.tag == "a" })),
        ),
    )
}

/** 図。Mermaid のほかの、地図や立体の図は、元の文をコードとして見せる */
internal fun readFigure(element: HtmlNode.Element): List<MarkdownBlock>? {
    val source = element.find { "data-plain" in it.attributes }?.attributes?.get("data-plain") ?: return null
    val code = readCode(HtmlNode.Element("pre", emptyMap(), listOf(HtmlNode.Text(source))))
    return listOf(if (element.attributes["data-type"] == "mermaid") MarkdownBlock.Diagram(code) else code)
}

private fun List<MarkdownSpan>.withoutPadding(): List<MarkdownSpan> {
    if (isEmpty()) return this
    val trimmed = listOf(first().copy(text = first().text.removePrefix(" "))) + drop(1)
    return (trimmed.dropLast(1) + trimmed.last().copy(text = trimmed.last().text.removeSuffix(" "))).joined()
}

/** 空白と改行を書いてあるまま読み、行ごとに分ける。タブは、4 文字ごとの位置までの空白に直す */
private fun readCodeLines(nodes: List<HtmlNode>): List<List<MarkdownSpan>> {
    val lines = mutableListOf(mutableListOf<MarkdownSpan>())
    var column = 0

    fun append(
        text: String,
        style: MarkdownStyle,
    ) {
        text.split('\n').forEachIndexed { index, part ->
            if (index > 0) {
                lines += mutableListOf<MarkdownSpan>()
                column = 0
            }
            val expanded =
                buildString {
                    for (char in part) {
                        if (char == '\t') repeat(tabWidthAt(column + length)) { append(' ') } else append(char)
                    }
                }
            column += expanded.length
            lines.last() += MarkdownSpan(expanded, style)
        }
    }

    fun appendAll(
        siblings: List<HtmlNode>,
        style: MarkdownStyle,
    ) {
        for (node in siblings) {
            when {
                node is HtmlNode.Text -> append(node.text, style)
                node is HtmlNode.Element && !node.isHidden() -> appendAll(node.children, node.styleInCode(style))
            }
        }
    }
    appendAll(nodes, MarkdownStyle())
    return lines.map { it.joined() }
}

/** コードの中の `code` は、外側のコードの見た目のままにする */
private fun HtmlNode.Element.styleInCode(style: MarkdownStyle) = styleOver(style).copy(isCode = false)

private const val LANGUAGE_CLASS = "highlight-source-"
