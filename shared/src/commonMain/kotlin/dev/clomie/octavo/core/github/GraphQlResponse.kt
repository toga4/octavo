package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/**
 * GraphQL の応答。
 *
 * 一部の項目だけが読めないとき、GitHub は読めた項目と、読めない理由の両方を返す。
 */
class GraphQlResponse<T>(
    /** 読めた項目。読めない項目が何を表すかは、呼び出し側が決める */
    val readable: T,
    val errors: List<GraphQlError>,
) {
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? get() = errors.firstOrNull()?.message

    /** 1 つでも読めない項目があれば、失敗にする */
    fun complete(): T {
        val error = errors.firstOrNull() ?: return readable
        throw error.toException()
    }
}

/** GitHub が、項目を 1 つ読めなかった理由 */
@Serializable
class GraphQlError(
    val message: String,
    val type: String? = null,
    /** 読めなかった項目までの、名前と番号の並び */
    private val path: List<JsonPrimitive> = emptyList(),
) {
    /** 読めなかった項目の名前 */
    val field: String? get() = path.lastOrNull()?.content

    internal fun toException(): GitHubException =
        if (type == "INSUFFICIENT_SCOPES") GitHubException.MissingScope() else GitHubException.Refused(message)
}
