package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** REST API の失敗の応答。非同期のマージの API だけは、理由を [details] に入れる */
@Serializable
internal class ErrorBody(
    private val message: String? = null,
    /** 文・文の一覧・項目の一覧の、どれかの形で返る */
    private val errors: JsonElement = JsonNull,
    private val details: ErrorBody? = null,
) {
    /** 断った理由。[message] は `Validation Failed` だけのことがあるため、[errors] があればそちらを使う */
    val reason: String?
        get() = errors.toReasons().joinToString("\n").ifEmpty { message ?: details?.reason }

    private fun JsonElement.toReasons(): List<String> =
        when (this) {
            is JsonPrimitive -> {
                listOfNotNull(contentOrNull?.ifBlank { null })
            }

            is JsonArray -> {
                flatMap { it.toReasons() }
            }

            // 決まった誤りの項目は、文を持たず、欄の名前と誤りの種類だけを持つ
            is JsonObject -> {
                listOfNotNull(
                    text("message") ?: listOfNotNull(text("field"), text("code")).joinToString(": ").ifEmpty { null },
                )
            }
        }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.ifBlank { null }

    companion object {
        /** 応答の [body] から理由を読む。JSON でなければ null を返す */
        fun reasonIn(body: String): String? =
            try {
                GitHubJson.decodeFromString<ErrorBody>(body).reason
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}
