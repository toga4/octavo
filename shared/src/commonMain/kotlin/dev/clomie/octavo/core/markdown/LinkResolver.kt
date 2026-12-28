package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.decodeUrl

/** リポジトリの中の文書。[commit] は、文書を読んだコミットである */
class DocumentSource(
    val place: CodePlace,
    val commit: String,
)

/**
 * 文書の中の相対パスのリンクと画像を、GitHub の URL に直す。
 *
 * GitHub の Web は文書のある場所から相対パスをたどるが、API が返す HTML では、書いてあるままになっている。
 * 画像は、文書と同じコミットのものを見せる。
 * 文書の中の見出しへのリンク (`#見出し`) には、文書の URL を付ける。見出しではない場所へのリンクは変えない。
 */
internal fun List<HtmlNode>.resolveLinks(source: DocumentSource): List<HtmlNode> {
    val links = LinkBase(source.place) { it.url() }
    val images = LinkBase(source.place.copy(revision = source.commit)) { it.rawUrl }
    val headings = headingIds().toSet()

    fun headingUrl(link: String): String? =
        link
            .takeIf { it.startsWith("#") }
            ?.drop(1)
            ?.decodeUrl()
            ?.takeIf { it in headings }
            ?.let(source.place::headingUrl)

    fun resolve(nodes: List<HtmlNode>): List<HtmlNode> =
        nodes.map { node ->
            // 見出しの隣のリンクは、見出しの名前を読むために残す
            if (node !is HtmlNode.Element || node.headingId() != null) return@map node
            // GitHub は、リンクの無い画像を、画像そのものへのリンクで囲む
            val linksToImage = node.find { it.tag == "img" }?.attributes?.get("src") == node.attributes["href"]
            val attributes =
                node.attributes.mapValues { (name, value) ->
                    when (name) {
                        "href" -> headingUrl(value) ?: (if (linksToImage) images else links).resolve(value)
                        "src", "srcset" -> images.resolve(value.trim())
                        else -> value
                    }
                }
            node.copy(attributes = attributes, children = resolve(node.children))
        }
    return resolve(this)
}

private fun List<HtmlNode>.headingIds(): List<String> =
    filterIsInstance<HtmlNode.Element>().flatMap { listOfNotNull(it.headingId()) + it.children.headingIds() }

/** 相対パスをたどり始める場所 */
private class LinkBase(
    place: CodePlace,
    urlOf: (CodePlace) -> String,
) {
    private val root = urlOf(place.at("")).toSegments()
    private val folder = urlOf(place).toSegments().dropLast(1)

    /** ファイルに書いてある [link] の行き先 */
    fun resolve(link: String): String {
        val isAbsolute = link.startsWith("//") || Scheme.containsMatchIn(link)
        if (link.isEmpty() || link.startsWith("#") || isAbsolute) return link
        val path = link.substringBefore('#').substringBefore('?')
        // `/` で始まるパスは、リポジトリの根からたどる
        val segments = (if (path.startsWith("/")) root else folder).toMutableList()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> {}

                ".." -> {
                    if (segments.size > root.size) segments.removeAt(segments.lastIndex)
                }

                else -> {
                    segments += part
                }
            }
        }
        return ORIGIN + segments.joinToString("/") + link.substring(path.length)
    }

    private fun String.toSegments() = removePrefix(ORIGIN).split('/')
}

private const val ORIGIN = "https://github.com/"

private val Scheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
