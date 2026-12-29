package dev.clomie.octavo.core.github

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.serializer

/** GraphQL の mutation の [name] を呼び、GitHub の状態を変える。GitHub が受け付けなければ、返した理由を添えて失敗にする */
suspend fun GitHubClient.mutate(
    name: String,
    input: JsonObjectBuilder.() -> Unit,
) {
    val query = mutationQuery(name, call = "$name(input: \$input) { clientMutationId }")
    val _ = mutate(query, buildJsonObject(input), JsonObject.serializer())
}

/**
 * 引数が 2 つの [GitHubClient.mutate] と同じことをし、変えた結果から [fields] を読む。
 *
 * [scope] は、普段のログインでは頼まない許可が要るときの、その名前である。
 */
suspend inline fun <reified T> GitHubClient.mutate(
    name: String,
    fields: String,
    scope: String? = null,
    noinline input: JsonObjectBuilder.() -> Unit,
): T {
    val query = mutationQuery(name, call = "result: $name(input: \$input) { $fields }")
    return mutate(query, buildJsonObject(input), serializer<MutationData<T>>(), scope).result
}

/**
 * GraphQL の mutation の [query] に [input] を渡し、GitHub の状態を変える。
 *
 * 権限が足りないために GitHub が断ったら、利用者に許可を足してもらうまで待ち、もう 1 回だけ送る。
 */
@PublishedApi
internal suspend fun <T> GitHubClient.mutate(
    query: String,
    input: JsonObject,
    deserializer: DeserializationStrategy<T>,
    scope: String? = null,
): T = askingScopes { graphql(query, buildJsonObject { put("input", input) }, deserializer, scope).complete() }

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
