package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.github.ParsedTextSerializer
import kotlinx.serialization.Serializable

/** GitHub の応答の中の、Markdown から作った HTML。応答を読むときに、[readMarkdown] で組み立てる */
typealias MarkdownHtml =
    @Serializable(MarkdownHtmlSerializer::class)
    List<MarkdownBlock>

/** 一覧の項目の中の参照を、題名に置き換えない [MarkdownHtml] */
typealias DocumentHtml =
    @Serializable(DocumentHtmlSerializer::class)
    List<MarkdownBlock>

object MarkdownHtmlSerializer : ParsedTextSerializer<List<MarkdownBlock>>("MarkdownHtml", { readMarkdown(it) })

object DocumentHtmlSerializer :
    ParsedTextSerializer<List<MarkdownBlock>>("DocumentHtml", { readMarkdown(it, expandsReferences = false) })
