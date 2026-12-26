package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.github.GitHubLink

/**
 * 一覧の項目の中にある、Issue と PR への参照に印を付ける。
 *
 * GitHub の Web は、一覧の項目の中の参照だけを、題名に置き換えて見せる。
 */
internal fun List<HtmlNode>.markReferences(isListed: Boolean = false): List<HtmlNode> =
    map { node ->
        when {
            node !is HtmlNode.Element -> node
            isListed && node.hasClass("issue-link") -> node.copy(attributes = node.attributes + (REFERENCE to ""))
            else -> node.copy(children = node.children.markReferences(isListed || node.tag == "li"))
        }
    }

/** [markReferences] が印を付けた参照。それ以外の要素なら null */
internal fun HtmlNode.Element.reference(): MarkdownReference? {
    if (REFERENCE !in attributes) return null
    // PR でも、`/issues/` の URL が入っている
    val link = attributes["data-url"]?.let(GitHubLink::of) as? GitHubLink.Issue ?: return null
    return MarkdownReference(link.ref.repository, link.ref.number)
}

/** 本文が含む参照 */
internal fun List<MarkdownBlock>.references(): Set<MarkdownReference> =
    spans().mapNotNullTo(mutableSetOf()) { it.reference }

/** 本文のすべての文 */
private fun List<MarkdownBlock>.spans(): List<MarkdownSpan> =
    flatMap { block ->
        when (block) {
            is MarkdownBlock.Heading -> block.text

            is MarkdownBlock.Paragraph -> block.text

            is MarkdownBlock.Items -> block.items.flatMap { it.content.spans() }

            is MarkdownBlock.Footnotes -> block.notes.flatMap { it.content.spans() }

            is MarkdownBlock.Quote -> block.content.spans()

            is MarkdownBlock.Alert -> block.content.spans()

            is MarkdownBlock.Details -> block.summary + block.content.spans()

            is MarkdownBlock.Table -> block.rows.flatten().flatMap { it.content.spans() }

            is MarkdownBlock.Images,
            is MarkdownBlock.Code,
            is MarkdownBlock.Diagram,
            is MarkdownBlock.Equation,
            MarkdownBlock.Divider,
            -> emptyList()
        }
    }

private const val REFERENCE = "octavo-reference"
