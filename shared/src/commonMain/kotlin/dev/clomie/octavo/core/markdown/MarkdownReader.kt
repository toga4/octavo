package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.markdown.MarkdownBlock.Alert

/**
 * GitHub が Markdown から作った HTML (`bodyHTML`) を読む。
 *
 * GitHub が HTML の形を変えても文が消えないように、知らない要素は、中身をそのまま読む。
 * [expandsReferences] なら、一覧の項目の中の Issue と PR への参照を、題名に置き換えて見せる。
 * [source] は、リポジトリの中の文書を読むときに渡す。相対パスのリンクをたどるために使う。
 */
fun readMarkdown(
    html: String,
    expandsReferences: Boolean = true,
    source: DocumentSource? = null,
): List<MarkdownBlock> {
    val nodes = parseHtml(html).let { if (source == null) it else it.resolveLinks(source) }
    return readBlocks(if (expandsReferences) nodes.markReferences() else nodes).numberTasks()
}

/** 続いて並ぶ文を 1 つの段落にまとめながら、[nodes] を読む */
internal fun readBlocks(
    nodes: List<HtmlNode>,
    alignment: MarkdownAlignment = MarkdownAlignment.Start,
): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val inline = mutableListOf<HtmlNode>()

    fun endParagraph() {
        blocks += readSpans(inline).splitImages(alignment)
        inline.clear()
    }

    for (node in nodes) {
        if (node is HtmlNode.Element && node.isBlock()) {
            endParagraph()
            blocks += readBlock(node, alignment)
        } else {
            inline += node
        }
    }
    endParagraph()
    return blocks
}

private fun HtmlNode.Element.isBlock(): Boolean =
    tag in BlockTags || isEquation() || (tag !in InlineTags && children.any { it is HtmlNode.Element && it.isBlock() })

private fun readBlock(
    element: HtmlNode.Element,
    alignment: MarkdownAlignment,
): List<MarkdownBlock> =
    when (element.tag) {
        "h1", "h2", "h3", "h4", "h5", "h6" -> listOfNotNull(readHeading(element))
        "ul", "ol" -> listOf(readItems(element))
        "dl" -> listOf(readDefinitions(element))
        "blockquote" -> listOf(MarkdownBlock.Quote(readBlocks(element.children)))
        "details" -> listOf(readDetails(element))
        "hr" -> listOf(MarkdownBlock.Divider)
        "pre" -> listOf(readCode(element, language = element.attributes["lang"]))
        "table" -> listOf(readTable(element))
        else -> readGitHubBlock(element) ?: readBlocks(element.children, element.alignment() ?: alignment)
    }

/** GitHub が決まったクラスを付けるまとまりを読む。知らない要素なら null を返す */
private fun readGitHubBlock(element: HtmlNode.Element): List<MarkdownBlock>? {
    val alert = AlertClasses.entries.firstOrNull { element.hasClass(it.key) }?.value
    return when {
        alert != null -> listOf(readAlert(element, alert))
        element.isEquation() -> listOf(MarkdownBlock.Equation(readFormula(element)))
        element.hasClass("highlight") -> readHighlight(element)
        element.hasClass("js-suggested-changes-blob") -> listOf(readSuggestion(element))
        element.hasClass("Box") -> readEmbeddedCode(element)
        element.hasClass("footnotes") -> listOf(readFootnotes(element))
        element.tag == "section" && "data-type" in element.attributes -> readFigure(element)
        else -> null
    }
}

private fun readHeading(element: HtmlNode.Element): MarkdownBlock? {
    val text = readSpans(element.children)
    return if (text.isEmpty()) null else MarkdownBlock.Heading(element.tag.last().digitToInt(), text)
}

private fun readDetails(element: HtmlNode.Element): MarkdownBlock {
    val summary = element.children.firstOrNull { it is HtmlNode.Element && it.tag == "summary" }
    return MarkdownBlock.Details(
        summary = readSpans(listOfNotNull(summary)).ifEmpty { listOf(MarkdownSpan("Details")) },
        isOpen = "open" in element.attributes,
        content = readBlocks(element.children - setOfNotNull(summary)),
    )
}

private fun readAlert(
    element: HtmlNode.Element,
    kind: Alert.Kind,
): MarkdownBlock {
    val isTitle = { node: HtmlNode -> node is HtmlNode.Element && node.hasClass("markdown-alert-title") }
    return Alert(kind, readBlocks(element.children.filterNot(isTitle)))
}

private fun readTable(table: HtmlNode.Element): MarkdownBlock =
    MarkdownBlock.Table(
        table.findAll("tr").map { row ->
            row.children.filterIsInstance<HtmlNode.Element>().map { cell ->
                MarkdownBlock.Cell(
                    content = readBlocks(cell.children, cell.alignment() ?: MarkdownAlignment.Start),
                    isHeader = cell.tag == "th",
                )
            }
        },
    )

private fun HtmlNode.Element.alignment(): MarkdownAlignment? =
    when (attributes["align"]?.lowercase()) {
        "left" -> MarkdownAlignment.Start
        "center" -> MarkdownAlignment.Center
        "right" -> MarkdownAlignment.End
        else -> null
    }

private val AlertClasses =
    mapOf(
        "markdown-alert-note" to Alert.Kind.Note,
        "markdown-alert-tip" to Alert.Kind.Tip,
        "markdown-alert-important" to Alert.Kind.Important,
        "markdown-alert-warning" to Alert.Kind.Warning,
        "markdown-alert-caution" to Alert.Kind.Caution,
    )

private val BlockTags =
    setOf(
        "address",
        "article",
        "aside",
        "blockquote",
        "center",
        "dd",
        "details",
        "div",
        "dl",
        "dt",
        "figure",
        "footer",
        "h1",
        "h2",
        "h3",
        "h4",
        "h5",
        "h6",
        "header",
        "hr",
        "li",
        "main",
        "nav",
        "ol",
        "p",
        "pre",
        "section",
        "table",
        "tbody",
        "td",
        "tfoot",
        "th",
        "thead",
        "tr",
        "ul",
    )

/** 中にまとまりがあっても、文として読む要素 */
private val InlineTags = setOf("a", "b", "code", "del", "em", "i", "kbd", "strong", "sub", "summary", "sup")
