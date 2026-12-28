package dev.clomie.octavo.core.github

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.serializer

// 応答を読む方法を、受け取る型から決める。それぞれの決まりは、GitHubClient の同じ名前の関数にある

suspend inline fun <reified T> GitHubClient.graphql(
    query: String,
    noinline variables: JsonObjectBuilder.() -> Unit = {},
): GraphQlResponse<T> = graphql(query, buildJsonObject(variables), serializer<T>())

suspend inline fun <reified T> GitHubClient.get(
    vararg path: String,
    query: Map<String, String> = emptyMap(),
): T = get(path.asList(), query, serializer<T>())

suspend inline fun <reified T> GitHubClient.get(
    path: List<String>,
    query: Map<String, String> = emptyMap(),
    scope: String? = null,
): T = get(path, query, serializer<T>(), scope = scope)

suspend inline fun <reified T> GitHubClient.put(
    vararg path: String,
    alsoReads: Set<Int> = emptySet(),
    noinline body: JsonObjectBuilder.() -> Unit,
): T = put(path.asList(), alsoReads, buildJsonObject(body), serializer<T>())

/** REST API の POST で、GitHub の状態を変える。GitHub が受け付けなければ、返した理由を添えて失敗にする */
suspend fun GitHubClient.post(
    vararg path: String,
    body: JsonObject = JsonObject(emptyMap()),
) {
    val _ = post(path.asList(), body)
}

/** REST API の POST で、GitHub の状態を変え、応答を [deserializer] で読む。GitHub が何も返さなければ、null を返す */
suspend fun <T : Any> GitHubClient.post(
    path: List<String>,
    body: JsonObject,
    deserializer: DeserializationStrategy<T>,
): T? {
    val response = post(path, body)
    return if (response.isEmpty()) null else readingResponse { GitHubJson.decodeFromString(deserializer, response) }
}

suspend inline fun <reified T : Any> GitHubClient.post(
    path: List<String>,
    noinline body: JsonObjectBuilder.() -> Unit,
): T? = post(path, buildJsonObject(body), serializer<T>())

suspend inline fun <reified T> GitHubClient.viewerRepositories(
    fields: String,
    condition: String = "",
): List<T> = viewerRepositories(fields, serializer<T>(), condition)

/** 権限が無い・見つからない・読めない形など、時間を空けても読めない情報は、null にする。通信の失敗とログアウトは、そのまま投げる */
suspend fun <T> optional(block: suspend () -> T): T? =
    try {
        block()
    } catch (e: GitHubException.SignedOut) {
        throw e
    } catch (e: GitHubException) {
        if (e.isTemporary) throw e
        null
    }

/** REST API の一覧を、最後のページまで読む。[load] は、渡した番号のページを [REST_PAGE_SIZE] 件ずつ読む */
suspend fun <T> allPages(load: suspend (page: Int) -> List<T>): List<T> {
    val items = mutableListOf<T>()
    var page = 1
    do {
        val next = load(page++)
        items += next
    } while (next.size == REST_PAGE_SIZE)
    return items
}

/** REST API が 1 回で返す件数の上限 */
const val REST_PAGE_SIZE = 100
