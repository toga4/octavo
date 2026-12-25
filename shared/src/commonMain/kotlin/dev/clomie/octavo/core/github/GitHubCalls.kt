package dev.clomie.octavo.core.github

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

suspend inline fun <reified T> GitHubClient.put(
    vararg path: String,
    alsoReads: Set<Int> = emptySet(),
    noinline body: JsonObjectBuilder.() -> Unit,
): T = put(path.asList(), alsoReads, buildJsonObject(body), serializer<T>())

suspend inline fun <reified T> GitHubClient.mutate(
    name: String,
    fields: String,
    noinline input: JsonObjectBuilder.() -> Unit,
): T = mutate(name, fields, serializer<T>(), input)
