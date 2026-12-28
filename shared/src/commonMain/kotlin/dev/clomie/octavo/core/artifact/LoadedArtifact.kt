package dev.clomie.octavo.core.artifact

import dev.clomie.octavo.core.markdown.MarkdownBlock

/** 開いた artifact と、その中身 */
class LoadedArtifact(
    val artifact: ItemArtifact,
    val content: Content,
) {
    sealed interface Content {
        class Document(
            val blocks: List<MarkdownBlock>,
        ) : Content

        /** 信用できない HTML。[PageRenderer] だけで動かす */
        class Page(
            val html: String,
        ) : Content

        /** アプリでは見られず、[url] をブラウザで開くもの */
        class Outside(
            val url: String,
        ) : Content
    }
}
