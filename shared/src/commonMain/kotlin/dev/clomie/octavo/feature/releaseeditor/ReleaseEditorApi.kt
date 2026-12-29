package dev.clomie.octavo.feature.releaseeditor

import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.path
import dev.clomie.octavo.core.github.post
import io.ktor.http.HttpMethod
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** GitHub にある Release */
data class StoredRelease(
    val text: ReleaseText,
    /** まだ公開していない */
    val isDraft: Boolean,
)

/** GitHub が、前の版からの変更を元に書いた文 */
@Serializable
data class ReleaseNotes(
    val name: String,
    val body: String,
)

/** Release を作り、書き換える。GraphQL には Release を変える mutation が無いため、REST を使う */
class ReleaseEditorApi(
    private val gitHub: GitHubClient,
) {
    private val refs = RefApi(gitHub)

    suspend fun load(
        repository: RepositoryRef,
        id: Long,
        defaultBranch: String,
    ): StoredRelease =
        coroutineScope {
            // 最新版が無ければ、見つからないと答える
            val latest = async { optional { gitHub.get<IdNode>(repository.path("releases", "latest")) } }
            val node = gitHub.get<ReleaseNode>(repository.path("releases", "$id"))
            node.toStored(defaultBranch, isLatest = latest.await()?.id == id)
        }

    suspend fun defaultBranch(repository: RepositoryRef): String =
        gitHub.get<RepositoryNode>(repository.path()).defaultBranch

    suspend fun hasTag(
        repository: RepositoryRef,
        tag: String,
    ): Boolean =
        gitHub
            .graphql<TagData>(TAG_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("tag", "refs/tags/$tag")
            }.complete()
            .repository.ref != null

    suspend fun tags(
        repository: RepositoryRef,
        word: String,
    ): List<String> = refs.tags(repository, word)

    suspend fun branches(
        repository: RepositoryRef,
        word: String,
    ): List<String> = refs.branches(repository, word)

    /** [target] は、まだ無いタグを付ける場所である */
    suspend fun notes(
        repository: RepositoryRef,
        tag: String,
        target: String?,
    ): ReleaseNotes =
        gitHub.post<ReleaseNotes>(repository.path("releases", "generate-notes")) {
            put("tag_name", tag)
            if (target != null) put("target_commitish", target)
        } ?: throw GitHubException.Refused("GitHub returned no release notes")

    /** [id] の Release を書き換える。null なら新しく作る。[isLatest] が null なら、最新版の印を変えない */
    suspend fun save(
        repository: RepositoryRef,
        id: Long?,
        text: ReleaseText,
        isDraft: Boolean,
        isLatest: Boolean?,
    ) {
        val body =
            buildJsonObject {
                put("tag_name", text.tag)
                if (text.target != null) put("target_commitish", text.target)
                put("name", text.title)
                put("body", text.body)
                put("draft", isDraft)
                put("prerelease", text.label == ReleaseLabel.Prerelease)
                if (isLatest != null) put("make_latest", "$isLatest")
            }
        val releases = repository.path("releases")
        if (id == null) {
            val _ = gitHub.post(releases, body)
        } else {
            gitHub.change(HttpMethod.Patch, releases + "$id", body)
        }
    }

    private companion object {
        const val TAG_QUERY = $$"""
            query($owner: String!, $repo: String!, $tag: String!) {
              repository(owner: $owner, name: $repo) { ref(qualifiedName: $tag) { id } }
            }
        """
    }
}

@Serializable
private class ReleaseNode(
    @SerialName("tag_name") private val tag: String,
    @SerialName("target_commitish") private val target: String? = null,
    private val name: String? = null,
    private val body: String? = null,
    @SerialName("draft") val isDraft: Boolean,
    @SerialName("prerelease") private val isPrerelease: Boolean,
) {
    fun toStored(
        defaultBranch: String,
        isLatest: Boolean,
    ) = StoredRelease(
        ReleaseText(
            tag,
            target?.takeIf { isDraft && it != defaultBranch },
            name?.takeIf { it.isNotBlank() && it != tag },
            // GitHub の Web で書いた文の改行は CRLF になる
            body.orEmpty().replace("\r\n", "\n"),
            when {
                isPrerelease -> ReleaseLabel.Prerelease

                // GitHub は、下書きを最新版にするかを覚えない。公開するときの既定と同じにする
                isLatest || isDraft -> ReleaseLabel.Latest

                else -> ReleaseLabel.None
            },
        ),
        isDraft,
    )
}

@Serializable
private class IdNode(
    val id: Long,
)

@Serializable
private class RepositoryNode(
    @SerialName("default_branch") val defaultBranch: String,
)

@Serializable
private class TagData(
    val repository: TagRepository,
)

@Serializable
private class TagRepository(
    val ref: TagNode? = null,
)

@Serializable
private class TagNode(
    val id: String,
)
