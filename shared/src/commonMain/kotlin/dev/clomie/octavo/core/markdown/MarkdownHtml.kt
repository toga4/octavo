package dev.clomie.octavo.core.markdown

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * GitHub の応答の中の、Markdown から作った HTML。応答を読むときに、[readMarkdown] で組み立てる。
 *
 * 文字のまま受け取って後から組み立てると、画面を描くスレッドで動き、長い本文で画面が引っかかる。
 */
typealias MarkdownHtml =
    @Serializable(MarkdownHtmlSerializer::class)
    List<MarkdownBlock>

/** 一覧の項目の中の参照を、題名に置き換えない [MarkdownHtml] */
typealias DocumentHtml =
    @Serializable(DocumentHtmlSerializer::class)
    List<MarkdownBlock>

object MarkdownHtmlSerializer : HtmlSerializer("MarkdownHtml", expandsReferences = true)

object DocumentHtmlSerializer : HtmlSerializer("DocumentHtml", expandsReferences = false)

sealed class HtmlSerializer(
    name: String,
    private val expandsReferences: Boolean,
) : KSerializer<List<MarkdownBlock>> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder) = readMarkdown(decoder.decodeString(), expandsReferences)

    override fun serialize(
        encoder: Encoder,
        value: List<MarkdownBlock>,
    ) = throw UnsupportedOperationException()
}
