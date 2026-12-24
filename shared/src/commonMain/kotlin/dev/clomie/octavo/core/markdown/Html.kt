package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.text.codePointToString

/** HTML の木の節 */
internal sealed interface HtmlNode {
    data class Text(
        val text: String,
    ) : HtmlNode

    data class Element(
        val tag: String,
        val attributes: Map<String, String>,
        val children: List<HtmlNode>,
    ) : HtmlNode {
        private val classes = attributes["class"].orEmpty().split(' ')

        fun hasClass(name: String) = name in classes
    }
}

/** この節の中の文字を、書いてあるまま返す */
internal val HtmlNode.text: String
    get() =
        when (this) {
            is HtmlNode.Text -> text
            is HtmlNode.Element -> children.joinToString("") { it.text }
        }

/** 中にある要素を、[isWanted] に合うものが見つかるまで、書いてある順に探す */
internal fun HtmlNode.Element.find(isWanted: (HtmlNode.Element) -> Boolean): HtmlNode.Element? =
    children.filterIsInstance<HtmlNode.Element>().firstNotNullOfOrNull { if (isWanted(it)) it else it.find(isWanted) }

/** 中にある [tag] の要素を、書いてある順に返す。見つけた要素の中は探さない */
internal fun HtmlNode.Element.findAll(tag: String): List<HtmlNode.Element> =
    children.filterIsInstance<HtmlNode.Element>().flatMap { if (it.tag == tag) listOf(it) else it.findAll(tag) }

/**
 * GitHub が返す HTML を木にする。
 *
 * GitHub は、閉じ忘れなどを直した HTML を返す。
 * 形の崩れた HTML を受け取っても、失敗にせず、文字を残す。
 */
internal fun parseHtml(source: String): List<HtmlNode> = HtmlParser(source).parse()

private class HtmlParser(
    private val source: String,
) {
    private class Open(
        val tag: String,
        val attributes: Map<String, String>,
    ) {
        val children = mutableListOf<HtmlNode>()
    }

    private val open = mutableListOf(Open("", emptyMap()))
    private var index = 0

    fun parse(): List<HtmlNode> {
        while (index < source.length) {
            when {
                source.startsWith("<!--", index) -> skipTo("-->")
                source.startsWith("</", index) -> readEnd()
                isStart() -> readStart()
                else -> readText()
            }
        }
        while (open.size > 1) closeLast()
        return open.single().children
    }

    private fun isStart() = source[index] == '<' && source.getOrNull(index + 1)?.isAsciiLetter() == true

    private fun skipTo(end: String) {
        val found = source.indexOf(end, index)
        index = if (found < 0) source.length else found + end.length
    }

    private fun readText() {
        // `<` で始まる文字は、タグでなければ文として読む
        val end = source.indexOf('<', index + 1).takeIf { it >= 0 } ?: source.length
        open.last().children += HtmlNode.Text(source.substring(index, end).decodeEntities())
        index = end
    }

    private fun readEnd() {
        val end = source.indexOf('>', index).takeIf { it >= 0 } ?: source.length
        val tag = source.substring(index + 2, end).trim().lowercase()
        index = minOf(end + 1, source.length)
        // 始まりの無い終わりは無視する
        val start = open.indexOfLast { it.tag == tag }
        if (start > 0) while (open.size > start) closeLast()
    }

    private fun readStart() {
        val nameEnd = source.indexOfFirst(index + 1) { it.isWhitespace() || it == '>' || it == '/' }
        val tag = source.substring(index + 1, nameEnd).lowercase()
        index = nameEnd
        val attributes = readAttributes()
        val isClosed = source.startsWith("/>", index)
        skipTo(">")
        // 入れ子が深すぎる要素は、中身を親に続けて並べる。木をたどる処理が、スタックを使い切らないようにするため
        if (open.size > MAX_DEPTH) return
        open += Open(tag, attributes)
        if (isClosed || tag in VoidTags) closeLast()
    }

    /** タグの終わりの手前まで、属性を読む */
    private fun readAttributes(): Map<String, String> {
        val attributes = mutableMapOf<String, String>()
        while (true) {
            index = source.indexOfFirst(index) { !it.isWhitespace() }
            if (index >= source.length || source[index] == '>' || source.startsWith("/>", index)) return attributes
            val nameEnd = source.indexOfFirst(index + 1) { it.isWhitespace() || it in "=>/" }
            val name = source.substring(index, nameEnd).lowercase()
            index = nameEnd
            attributes[name] = if (source.getOrNull(index) == '=') readValue() else ""
        }
    }

    private fun readValue(): String {
        val start = index + 1
        val quote = source.getOrNull(start)?.takeIf { it == '"' || it == '\'' }
        val from = if (quote == null) start else start + 1
        val end = source.indexOfFirst(from) { if (quote == null) it.isWhitespace() || it == '>' else it == quote }
        index = if (quote == null) end else minOf(end + 1, source.length)
        return source.substring(minOf(from, end), end).decodeEntities()
    }

    private fun closeLast() {
        val last = open.removeAt(open.lastIndex)
        open.last().children += HtmlNode.Element(last.tag, last.attributes, last.children)
    }

    private companion object {
        const val MAX_DEPTH = 100
        val VoidTags =
            setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr")
    }
}

private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

/** [start] 以降で [isWanted] に合う最初の位置。無ければ、文字列の終わり */
private inline fun String.indexOfFirst(
    start: Int,
    isWanted: (Char) -> Boolean,
): Int {
    for (index in start until length) if (isWanted(this[index])) return index
    return length
}

/** 文字参照を文字に直す。知らない名前の文字参照は、書いてあるまま残す */
private fun String.decodeEntities(): String {
    if ('&' !in this) return this
    return Entity.replace(this) { match ->
        val (number, hex, name) = match.destructured
        val code = if (name.isEmpty()) number.toIntOrNull() ?: hex.toIntOrNull(radix = 16) else NamedEntities[name]
        if (code == null || code !in CodePoints || code in Surrogates) match.value else code.codePointToString()
    }
}

private val Entity = Regex("""&(?:#(\d{1,7})|#[xX]([0-9a-fA-F]{1,6})|(\w+));""")
private val CodePoints = 1..0x10FFFF
private val Surrogates = 0xD800..0xDFFF
private val NamedEntities =
    mapOf("amp" to 0x26, "lt" to 0x3C, "gt" to 0x3E, "quot" to 0x22, "apos" to 0x27, "nbsp" to 0xA0)
