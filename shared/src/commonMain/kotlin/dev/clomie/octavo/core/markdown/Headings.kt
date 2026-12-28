package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.github.decodeUrl

/** 見出しと、その隣に GitHub が置く、見出しを指すリンク */
internal fun readNamedHeading(element: HtmlNode.Element): List<MarkdownBlock> {
    val id = element.find { it.headingId() != null }?.headingId()
    return readBlocks(element.children).map { if (it is MarkdownBlock.Heading) it.copy(id = id) else it }
}

/** 見出しの隣のリンクが指す、見出しの名前。ほかの要素では null */
internal fun HtmlNode.Element.headingId(): String? =
    attributes["href"]?.takeIf { hasClass("anchor") && it.startsWith("#") }?.drop(1)?.decodeUrl()

internal fun readHeading(element: HtmlNode.Element): MarkdownBlock? {
    val text = readSpans(element.children)
    return if (text.isEmpty()) null else MarkdownBlock.Heading(element.tag.last().digitToInt(), text)
}

/** 見出しを、文書に並ぶ順に集める。引用や折りたたみの中も含む */
internal fun List<MarkdownBlock>.headings(): List<MarkdownBlock.Heading> =
    flatMap { block ->
        if (block is MarkdownBlock.Heading) listOf(block) else block.nested().flatMap { it.headings() }
    }
