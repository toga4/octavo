package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.github.CodePlace

/** リポジトリの中の文書。[commit] は、文書を読んだコミットである */
class DocumentSource(
    val place: CodePlace,
    val commit: String,
)

/**
 * 文書の中の相対パスのリンクと画像を、GitHub の URL に直す。
 *
 * GitHub の Web は文書のある場所から相対パスをたどるが、API が返す HTML では、書いてあるままになっている。
 * 画像は、文書と同じコミットのものを見せる。ページの中の場所 (`#見出し`) へのリンクは変えない。
 */
internal fun List<HtmlNode>.resolveLinks(source: DocumentSource): List<HtmlNode> {
    val links = source.place.url().toSegments()
    val images =
        source.place
            .copy(revision = source.commit)
            .rawUrl
            .toSegments()

    fun resolve(nodes: List<HtmlNode>): List<HtmlNode> =
        nodes.map { node ->
            if (node !is HtmlNode.Element) return@map node
            val attributes =
                node.attributes.mapValues { (name, value) ->
                    when (name) {
                        "href" -> links.resolve(value)
                        "src", "srcset" -> images.resolve(value.trim())
                        else -> value
                    }
                }
            node.copy(attributes = attributes, children = resolve(node.children))
        }
    return resolve(this)
}

private fun String.toSegments() = removePrefix(ORIGIN).split('/')

/** この URL のファイルに書いてある [link] の行き先 */
private fun List<String>.resolve(link: String): String {
    if (link.isEmpty() || link.startsWith("#") || link.startsWith("//") || Scheme.containsMatchIn(link)) return link
    val path = link.substringBefore('#').substringBefore('?')
    // `/` で始まるパスは、リポジトリの根からたどる
    val root = subList(0, REVISION_END)
    val segments = (if (path.startsWith("/")) root else dropLast(1)).toMutableList()
    for (part in path.split('/')) {
        when (part) {
            "", "." -> {}

            ".." -> {
                segments.removeLastOrNull()
            }

            else -> {
                segments += part
            }
        }
    }
    return ORIGIN + segments.joinToString("/") + link.substring(path.length)
}

private const val ORIGIN = "https://github.com/"

/** `所有者/名前/blob/版` の数。版の名前に含む `/` は、URL の中では区切りと見分けられない */
private const val REVISION_END = 4

private val Scheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
