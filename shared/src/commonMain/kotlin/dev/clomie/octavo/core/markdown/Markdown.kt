package dev.clomie.octavo.core.markdown

/** Markdown の文書の 1 つのまとまり */
sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val content: List<MarkdownSpan>,
    ) : MarkdownBlock

    data class Paragraph(
        val content: List<MarkdownSpan>,
    ) : MarkdownBlock

    /** [marker] は行頭の記号で、番号付きなら番号、タスクなら null */
    data class ListItem(
        val depth: Int,
        val marker: String?,
        val isDone: Boolean,
        val content: List<MarkdownSpan>,
    ) : MarkdownBlock

    data class Quote(
        val content: List<MarkdownSpan>,
    ) : MarkdownBlock

    data class Code(
        val text: String,
    ) : MarkdownBlock

    data object Divider : MarkdownBlock
}

/** 同じ見た目が続く文字 */
data class MarkdownSpan(
    val text: String,
    val isBold: Boolean = false,
    val isCode: Boolean = false,
    val isStruck: Boolean = false,
    val url: String? = null,
)

/**
 * PR の本文を読むのに要る書き方だけを解析する。
 *
 * 表は組まずに、書いてある文字のまま [MarkdownBlock.Code] にする。
 */
fun parseMarkdown(source: String): List<MarkdownBlock> {
    val lines = source.replace("\r\n", "\n").replace(Comment, "").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraph = mutableListOf<String>()

    fun endParagraph() {
        if (paragraph.isNotEmpty()) {
            val content = parseSpans(paragraph.joinToString("\n").trim())
            if (content.isNotEmpty()) blocks += MarkdownBlock.Paragraph(content)
            paragraph.clear()
        }
    }

    var index = 0
    while (index < lines.size) {
        val line = lines[index]
        val fence = Fence.find(line)?.groupValues?.get(1)
        val block =
            when {
                fence != null -> {
                    val end =
                        (index + 1..lines.lastIndex).firstOrNull { lines[it].trim().startsWith(fence) } ?: lines.size
                    val code = MarkdownBlock.Code(lines.subList(index + 1, end).joinToString("\n"))
                    index = end
                    code
                }

                line.trimStart().startsWith("|") -> {
                    val end =
                        (index..lines.lastIndex).firstOrNull { !lines[it].trimStart().startsWith("|") } ?: lines.size
                    val table = lines.subList(index, end).filterNot { it.matches(TableRule) }
                    index = end - 1
                    MarkdownBlock.Code(table.joinToString("\n") { it.trim() })
                }

                else -> {
                    parseLine(line)
                }
            }
        when {
            block != null -> {
                endParagraph()
                blocks += block
            }

            line.isBlank() -> {
                endParagraph()
            }

            else -> {
                paragraph += line.trim()
            }
        }
        index++
    }
    endParagraph()
    return blocks
}

private fun parseLine(line: String): MarkdownBlock? {
    if (line.matches(Rule)) return MarkdownBlock.Divider
    Heading.matchEntire(line)?.let { match ->
        val (marks, text) = match.destructured
        return MarkdownBlock.Heading(marks.length, parseSpans(text))
    }
    Item.matchEntire(line)?.let { match ->
        val (indent, marker, task, text) = match.destructured
        return MarkdownBlock.ListItem(
            depth = indent.replace("\t", "  ").length / 2,
            marker = if (task.isNotEmpty()) null else marker.takeIf { it.first().isDigit() } ?: "•",
            isDone = task.contains('x', ignoreCase = true),
            content = parseSpans(text),
        )
    }
    return Quote.matchEntire(line)?.let { MarkdownBlock.Quote(parseSpans(it.groupValues[1])) }
}

private fun parseSpans(
    source: String,
    outer: MarkdownSpan = MarkdownSpan(""),
): List<MarkdownSpan> {
    val spans = mutableListOf<MarkdownSpan>()
    var position = 0

    fun addText(end: Int) {
        if (end > position) spans += outer.copy(text = source.substring(position, end))
    }

    for (match in Inline.findAll(source)) {
        addText(match.range.first)
        position = match.range.last + 1
        spans += match.toSpans(outer)
    }
    addText(source.length)
    return spans
}

private fun MatchResult.toSpans(outer: MarkdownSpan): List<MarkdownSpan> {
    fun group(name: String) = groups[name]?.value
    val code = group("code")
    val image = group("image")
    val link = group("link")
    val bold = group("bold")
    val struck = group("struck")
    val url = group("url")
    return when {
        code != null -> listOf(outer.copy(text = code, isCode = true))

        image != null -> listOf(outer.copy(text = group("alt").orEmpty().ifEmpty { "画像" }, url = outer.url ?: image))

        link != null -> parseSpans(group("label").orEmpty(), outer.copy(url = link))

        bold != null -> parseSpans(bold, outer.copy(isBold = true))

        struck != null -> parseSpans(struck, outer.copy(isStruck = true))

        url != null -> listOf(outer.copy(text = url, url = outer.url ?: url))

        // HTML のタグは表示しない
        else -> emptyList()
    }
}

private val Comment = Regex("""<!--[\s\S]*?-->""")
private val Fence = Regex("""^\s*(```|~~~)""")
private val TableRule = Regex("""\s*\|[\s:|-]+\|?\s*""")
private val Rule = Regex("""\s{0,3}([-*_])(\s*\1){2,}\s*""")
private val Heading = Regex("""\s{0,3}(#{1,6})\s+(.*?)(?:\s+#+)?\s*""")
private val Item = Regex("""(\s*)([-*+]|\d+[.)])\s+(\[[ xX]]\s+)?(.*)""")
private val Quote = Regex("""\s{0,3}>\s?(.*)""")
private val Inline =
    Regex(
        listOf(
            """(?<ticks>`+)(?<code>.+?)\k<ticks>""",
            """!\[(?<alt>[^\]]*)]\((?<image>[^)\s]+)[^)]*\)""",
            """\[(?<label>(?:!\[[^\]]*]\([^)]*\)|[^\]])+)]\((?<link>[^)\s]+)[^)]*\)""",
            """\*\*(?<bold>.+?)\*\*""",
            """~~(?<struck>.+?)~~""",
            """(?<url>https?://[^\s<>()]+)""",
            """</?[a-zA-Z][^>]*>""",
        ).joinToString("|"),
    )
