package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonObject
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
): T = get(path, query, serializer<T>())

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
    val _ = post(path.asList(), body, JsonElement.serializer())
}

suspend inline fun <reified T : Any> GitHubClient.post(
    path: List<String>,
    noinline body: JsonObjectBuilder.() -> Unit,
): T? = post(path, buildJsonObject(body), serializer<T>())

suspend inline fun <reified T> GitHubClient.viewerRepositories(
    fields: String,
    condition: String = "",
): List<T> = viewerRepositories(fields, serializer<T>(), condition)

/** 引数が 2 つの [GitHubClient.mutate] と同じことをし、変えた結果から [fields] を読む */
suspend inline fun <reified T> GitHubClient.mutate(
    name: String,
    fields: String,
    noinline input: JsonObjectBuilder.() -> Unit,
): T {
    val query = mutationQuery(name, call = "result: $name(input: \$input) { $fields }")
    return graphql<MutationData<T>>(query) { putJsonObject("input", input) }.complete().result
}

@PublishedApi
@Serializable
internal class MutationData<T>(
    val result: T,
)

/** [name] の mutation を [call] で呼ぶ問い合わせ。GitHub の mutation の入力の型は、どれも mutation の名前から決まる */
@PublishedApi
internal fun mutationQuery(
    name: String,
    call: String,
) = "mutation(\$input: ${name.replaceFirstChar(Char::uppercaseChar)}Input!) { $call }"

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

/** [place] のファイルを、[accept] の形式で返す */
suspend fun GitHubClient.file(
    place: CodePlace,
    accept: String = GitHubClient.RAW,
): String = text(place.contentsPath, place.contentsQuery, accept)

/** REST API でファイルを読む場所 */
internal val CodePlace.contentsPath: List<String>
    get() = listOf("repos", repository.owner, repository.name, "contents") + path.split('/')

/** REST API で読む版。指定しなければ、既定のブランチになる */
internal val CodePlace.contentsQuery: Map<String, String>
    get() = listOfNotNull(revision?.let { "ref" to it }).toMap()
