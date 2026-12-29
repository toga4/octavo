package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.path
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.setReaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 1 つの Release を、ファイルの一覧と一緒に読む */
class ReleaseApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: ReleaseRef): Release =
        read(ref.repository, ref.tag) ?: throw GitHubException.BadStatus(NOT_FOUND, "Release ${ref.tag} not found")

    /** GitHub が最新版として示すもの。無ければ null */
    suspend fun latest(repository: RepositoryRef): Release? = read(repository, tag = null)

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: ReleaseRef): String? = gitHub.titles[ref.url]

    suspend fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(subjectId, kind, isOn)

    private suspend fun read(
        repository: RepositoryRef,
        tag: String?,
    ): Release? {
        val node =
            gitHub
                .graphql<ReleaseData>(if (tag == null) LATEST_QUERY else TAG_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    if (tag != null) put("tag", tag)
                }.complete()
                .repository
        val release = node.release ?: return null
        val path = repository.path("releases", "${release.databaseId}", "assets")
        val assets =
            allPages { page ->
                gitHub.get<List<AssetNode>>(path, mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"))
            }
        return release.toRelease(repository, assets, node.canWrite).also {
            gitHub.titles.remember(it.ref.url, it.title)
        }
    }

    @Serializable
    private class ReleaseData(
        val repository: RepositoryNode,
    )

    @Serializable
    private class RepositoryNode(
        val release: ReleaseNode? = null,
        private val viewerPermission: String? = null,
        private val isArchived: Boolean = false,
    ) {
        val canWrite: Boolean get() = !isArchived && viewerPermission in WRITERS
    }

    private companion object {
        const val NOT_FOUND = 404
        const val LATEST_QUERY =
            "query(\$owner: String!, \$repo: String!) { repository(owner: \$owner, name: \$repo) { " +
                "viewerPermission isArchived release: latestRelease { ${ReleaseNode.FIELDS} } } }"
        const val TAG_QUERY =
            "query(\$owner: String!, \$repo: String!, \$tag: String!) { repository(owner: \$owner, name: \$repo) { " +
                "viewerPermission isArchived release(tagName: \$tag) { ${ReleaseNode.FIELDS} } } }"
    }
}
