package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.GitHubJson
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/** 見つけたファイルかフォルダー */
class FoundCode<T>(
    /** 見つけた場所。版の名前とパスの境目を、確かめて直したもの */
    val place: CodePlace,
    /** 版が指すコミット。画面を開いている間に push があっても、同じ内容を読むために使う */
    val commit: String,
    val content: T,
)

/**
 * [place] にあるものの、[fields] の項目を読む。空のリポジトリなら null を返す。
 *
 * ブランチの名前は `/` を含むことがあるため、`/blob/feature/x/a.kt` のような URL からは、名前とパスの境目が分からない。
 * [CodePlace.revision] を短い名前とみなし、境目を後ろへずらした場所も一緒に調べて、初めに見つかったものを返す。
 */
suspend inline fun <reified T> GitHubClient.findCode(
    place: CodePlace,
    fields: String,
): FoundCode<T>? = findCode(place, fields, serializer<T>())

@PublishedApi
internal suspend fun <T> GitHubClient.findCode(
    place: CodePlace,
    fields: String,
    deserializer: DeserializationStrategy<T>,
): FoundCode<T>? {
    val places = place.candidates()
    val arguments = places.indices.joinToString("") { ", ${'$'}content$it: String!, ${'$'}commit$it: String!" }
    val objects =
        places.indices.joinToString(" ") {
            "content$it: object(expression: ${'$'}content$it) { $fields } " +
                "commit$it: object(expression: ${'$'}commit$it) { oid }"
        }
    val query =
        "query(${'$'}owner: String!, ${'$'}repo: String!$arguments) { " +
            "repository(owner: ${'$'}owner, name: ${'$'}repo) { defaultBranchRef { name } $objects } }"
    val repository =
        graphql<FoundData>(query) {
            put("owner", place.repository.owner)
            put("repo", place.repository.name)
            places.forEachIndexed { index, candidate ->
                val revision = candidate.revision ?: "HEAD"
                put("content$index", "$revision:${candidate.path}")
                put("commit$index", "$revision^{commit}")
            }
        }.complete().repository
    val branch = repository["defaultBranchRef"] ?: JsonNull
    for ((index, candidate) in places.withIndex()) {
        val content = repository["content$index"]?.takeIf { it != JsonNull } ?: continue
        val commit = repository["commit$index"]?.takeIf { it != JsonNull } ?: continue
        val name = candidate.revision ?: branch.read<BranchNode>().name
        return FoundCode(
            candidate.copy(revision = name),
            commit.read<CommitNode>().oid,
            GitHubJson.decodeFromJsonElement(deserializer, content),
        )
    }
    if (branch == JsonNull) return null
    throw GitHubException.Refused("${place.revision.orEmpty()} に ${place.path.ifEmpty { "ファイル" }} が無い")
}

/** 版の名前とパスの境目を、後ろへずらした場所。既定のブランチを指すか、パスが無ければ、ずらさない */
private fun CodePlace.candidates(): List<CodePlace> {
    val revision = revision ?: return listOf(this)
    val parts = path.split('/').filter { it.isNotEmpty() }
    return (0..minOf(parts.size, MAX_SHIFT)).map { count ->
        copy(
            revision = (listOf(revision) + parts.take(count)).joinToString("/"),
            path = parts.drop(count).joinToString("/"),
        )
    }
}

private inline fun <reified T> JsonElement.read(): T = GitHubJson.decodeFromJsonElement(serializer<T>(), this)

/** ブランチの名前に含む `/` の数の、見込みの上限 */
private const val MAX_SHIFT = 5

@Serializable
private class FoundData(
    val repository: JsonObject,
)

@Serializable
private class BranchNode(
    val name: String,
)

@Serializable
private class CommitNode(
    val oid: String,
)
