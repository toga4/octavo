package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.markdown.MarkdownBlock.Item
import dev.clomie.octavo.core.markdown.MarkdownBlock.Marker

/** 箇条書きと番号の一覧 */
internal fun readItems(list: HtmlNode.Element): MarkdownBlock.Items {
    val items = list.children.filterIsInstance<HtmlNode.Element>()
    val start = list.attributes["start"]?.toIntOrNull() ?: 1
    return MarkdownBlock.Items(
        items =
            items.mapIndexed { index, item ->
                val marker = if (list.tag == "ol") Marker.Number(start + index) else Marker.Bullet
                Item(
                    item.checkbox()?.let { Marker.Task("checked" in it.attributes, index = UNNUMBERED) } ?: marker,
                    readItem(item),
                    item.attributes["id"],
                )
            },
        isLoose = items.any { item -> item.children.any { it is HtmlNode.Element && it.tag == "p" } },
    )
}

/** 番号は、本文をすべて読んだ後に [numberTasks] が付ける */
private const val UNNUMBERED = -1

/** 一覧の直下に、項目ではない要素があっても、中身を残す */
private fun readItem(item: HtmlNode.Element) = readBlocks(if (item.tag == "li") item.children else listOf(item))

/** この項目のチェックボックス。入れ子の項目のものは含まない */
private fun HtmlNode.Element.checkbox(): HtmlNode.Element? {
    if (!hasClass("task-list-item")) return null
    val holder = children.firstOrNull { it is HtmlNode.Element && it.tag == "p" } as? HtmlNode.Element ?: this
    return (children + holder.children)
        .filterIsInstance<HtmlNode.Element>()
        .firstOrNull { it.tag == "input" && it.attributes["type"] == "checkbox" }
}

/** 用語と説明の一覧 */
internal fun readDefinitions(list: HtmlNode.Element) =
    MarkdownBlock.Items(
        list.children.filterIsInstance<HtmlNode.Element>().map { item ->
            if (item.tag == "dt") {
                val text = readSpans(item.children, MarkdownStyle(isBold = true))
                Item(Marker.None, listOf(MarkdownBlock.Paragraph(text)))
            } else {
                val content = MarkdownBlock.Items(listOf(Item(Marker.None, readBlocks(item.children))))
                Item(Marker.None, listOf(content))
            }
        },
    )

internal fun readFootnotes(element: HtmlNode.Element): MarkdownBlock {
    val list = element.find { it.tag == "ol" }
    return MarkdownBlock.Footnotes(list?.let { readItems(it).items }.orEmpty())
}
