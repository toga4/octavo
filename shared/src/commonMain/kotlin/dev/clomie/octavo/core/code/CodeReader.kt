package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.GitHubJson
import dev.clomie.octavo.core.github.WRITERS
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
    /** 版がタグだった */
    val isTag: Boolean,
    /** リポジトリの既定のブランチ */
    val defaultBranch: String?,
    /** 版がブランチで、利用者がコミットできる */
    val canCommit: Boolean,
    val content: T,
)

/**
 * [place] にあるものの、[fields] の項目を読む。空のリポジトリなら null を返す。
 *
 * [commit] があれば、その時点のものを読む。無ければ、版の名前が今指すコミットを読む。
 * ブランチの名前は `/` を含むことがあるため、`/blob/feature/x/a.kt` のような URL からは、名前とパスの境目が分からない。
 * [CodePlace.revision] を短い名前とみなし、境目を後ろへずらした場所も一緒に調べて、初めに見つかったものを返す。
 */
suspend inline fun <reified T> GitHubClient.findCode(
    place: CodePlace,
    fields: String,
    commit: String? = null,
): FoundCode<T>? = findCode(place, fields, commit, serializer<T>())

@PublishedApi
internal suspend fun <T> GitHubClient.findCode(
    place: CodePlace,
    fields: String,
    commit: String?,
    deserializer: DeserializationStrategy<T>,
): FoundCode<T>? {
    val places = if (commit == null) place.candidates() else listOf(place)
    val arguments =
        places.indices.joinToString("") {
            $$", $content$$it: String!, $commit$$it: String!, $tag$$it: String!, $branch$$it: String!"
        }
    val objects =
        places.indices.joinToString(" ") {
            $$"content$$it: object(expression: $content$$it) { $$fields } " +
                $$"commit$$it: object(expression: $commit$$it) { oid } " +
                $$"tag$$it: ref(qualifiedName: $tag$$it) { name } " +
                $$"branch$$it: ref(qualifiedName: $branch$$it) { name }"
        }
    val query =
        $$"query($owner: String!, $repo: String!$$arguments) { " +
            $$"repository(owner: $owner, name: $repo) { " +
            $$"defaultBranchRef { name } viewerPermission isArchived $$objects } }"
    val repository =
        graphql<FoundData>(query) {
            put("owner", place.repository.owner)
            put("repo", place.repository.name)
            places.forEachIndexed { index, candidate ->
                val revision = commit ?: candidate.revision ?: "HEAD"
                put("content$index", "$revision:${candidate.path}")
                put("commit$index", "$revision^{commit}")
                put("tag$index", "refs/tags/${candidate.revision.orEmpty()}")
                put("branch$index", "$BRANCH_PREFIX${candidate.revision.orEmpty()}")
            }
        }.complete().repository
    val branch = repository.present("defaultBranchRef")?.read<BranchNode>()?.name
    val found =
        places.withIndex().firstNotNullOfOrNull { (index, candidate) ->
            val content = repository.present("content$index")
            val oid = repository.present("commit$index")?.read<CommitNode>()?.oid
            if (content == null || oid == null) return@firstNotNullOfOrNull null
            FoundCode(
                candidate.copy(revision = candidate.revision ?: branch),
                oid,
                isTag = repository.present("tag$index") != null,
                defaultBranch = branch,
                canCommit =
                    repository.canPush() && (candidate.revision == null || repository.present("branch$index") != null),
                GitHubJson.decodeFromJsonElement(deserializer, content),
            )
        }
    if (found != null || branch == null) return found
    throw GitHubException.Refused("${place.path.ifEmpty { "Root folder" }} not found in ${place.revision.orEmpty()}")
}

private fun JsonObject.present(name: String): JsonElement? = this[name]?.takeIf { it != JsonNull }

private fun JsonObject.canPush(): Boolean =
    present("isArchived")?.read<Boolean>() == false &&
        present("viewerPermission")?.read<String>() in WRITERS

/** 版の名前とパスの境目を、後ろへずらした場所。既定のブランチを指すか、パスが無ければ、ずらさない */
internal fun CodePlace.candidates(): List<CodePlace> {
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
