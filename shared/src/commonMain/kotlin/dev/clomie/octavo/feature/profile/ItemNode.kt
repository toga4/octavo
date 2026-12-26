package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.repository.LanguageNode
import dev.clomie.octavo.core.repository.RepositorySummaryNode
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

/** GraphQL の `PinnableItem` を受け取る形。リポジトリと Gist で形が違うため、種類を見てから読む */
@Serializable(ItemNode.Serializer::class)
internal class ItemNode(
    val item: ShowcaseItem,
) {
    object Serializer : KSerializer<ItemNode> {
        override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

        override fun deserialize(decoder: Decoder): ItemNode {
            val input = decoder as JsonDecoder
            val element = input.decodeJsonElement()

            fun <T> read(strategy: DeserializationStrategy<T>) = input.json.decodeFromJsonElement(strategy, element)
            return ItemNode(
                when (element.jsonObject["__typename"]?.jsonPrimitive?.content) {
                    "Gist" -> read(GistNode.serializer()).toItem()
                    else -> ShowcaseItem.Repository(read(RepositorySummaryNode.serializer()).toSummary())
                },
            )
        }

        override fun serialize(
            encoder: Encoder,
            value: ItemNode,
        ) = throw UnsupportedOperationException()
    }

    companion object {
        const val FIELDS =
            "__typename " +
                "... on Repository { ${RepositorySummaryNode.FIELDS} } " +
                "... on Gist { gistName: name gistDescription: description url updatedAt stargazerCount " +
                "files(limit: 1) { name language { ${LanguageNode.FIELDS} } } }"
    }
}

@Serializable
private class GistNode(
    /** ファイルが無いときに代わりに見せる、文字の並び */
    @SerialName("gistName") private val id: String,
    @SerialName("gistDescription") private val description: String? = null,
    private val url: String,
    private val updatedAt: Instant,
    private val stargazerCount: Int = 0,
    private val files: List<GistFileNode?> = emptyList(),
) {
    fun toItem(): ShowcaseItem {
        val file = files.firstOrNull()
        return ShowcaseItem.Gist(
            file?.name ?: id,
            description?.ifBlank { null },
            file?.language?.toLanguage(),
            stargazerCount,
            updatedAt,
            url,
        )
    }
}

@Serializable
private class GistFileNode(
    val name: String? = null,
    val language: LanguageNode? = null,
)
