package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 前の版からの変更 */
data class ReleaseChanges(
    val previous: String,
    /** 前の版の後に足したコミットの数 */
    val commits: Int,
)

/** 前の版のタグ。無ければ null */
data class PreviousTags(
    /** 正式な版から見た、前の版。試しの版を飛ばす */
    private val release: String?,
    /** 試しの版から見た、前の版 */
    private val prerelease: String?,
) {
    fun of(isPrerelease: Boolean): String? = if (isPrerelease) prerelease else release
}

class ReleaseChangesApi(
    private val gitHub: GitHubClient,
) {
    /** [ref] と、その前の版を比べる。前の版が無いか、新しいものから数えて [RECENT] 件より古ければ null */
    suspend fun load(ref: ReleaseRef): ReleaseChanges? {
        val published = published(ref.repository)
        val release = published.find { it.tagName == ref.tag } ?: return null
        val previous = published.before(ref.tag).of(release.isPrerelease) ?: return null
        val comparison =
            gitHub
                .graphql<CompareData>(COMPARE_QUERY) {
                    put("owner", ref.repository.owner)
                    put("repo", ref.repository.name)
                    put("base", "refs/tags/$previous")
                    put("head", "refs/tags/${ref.tag}")
                }.complete()
                .repository.ref
                ?.compare ?: return null
        return ReleaseChanges(previous, comparison.aheadBy)
    }

    /** [isPublished] が false なら、[ref] をこれから公開する版として、公開しているもの全部から選ぶ */
    suspend fun previous(
        ref: ReleaseRef,
        isPublished: Boolean,
    ): PreviousTags {
        val published = published(ref.repository)
        return if (isPublished) published.before(ref.tag) else published.toPreviousTags()
    }

    /** 公開している Release。新しいものから順に並べる */
    private suspend fun published(repository: RepositoryRef): List<RecentNode> =
        gitHub
            .graphql<RecentData>(RECENT_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
            }.complete()
            .repository.releases.nodes
            .filter { !it.isDraft }

    private fun List<RecentNode>.before(tag: String) = dropWhile { it.tagName != tag }.drop(1).toPreviousTags()

    private fun List<RecentNode>.toPreviousTags() =
        PreviousTags(release = firstOrNull { !it.isPrerelease }?.tagName, prerelease = firstOrNull()?.tagName)

    @Serializable
    private class RecentData(
        val repository: RecentRepository,
    )

    @Serializable
    private class RecentRepository(
        val releases: Recent,
    )

    @Serializable
    private class Recent(
        val nodes: List<RecentNode>,
    )

    @Serializable
    private class RecentNode(
        val tagName: String,
        val isDraft: Boolean,
        val isPrerelease: Boolean,
    )

    @Serializable
    private class CompareData(
        val repository: ComparedRepository,
    )

    @Serializable
    private class ComparedRepository(
        val ref: ComparedRef? = null,
    )

    @Serializable
    private class ComparedRef(
        val compare: Comparison? = null,
    )

    @Serializable
    private class Comparison(
        val aheadBy: Int,
    )

    private companion object {
        const val RECENT = 100
        const val RECENT_QUERY =
            "query(\$owner: String!, \$repo: String!) { repository(owner: \$owner, name: \$repo) { " +
                "releases(first: $RECENT, orderBy: { field: CREATED_AT, direction: DESC }) { " +
                "nodes { tagName isDraft isPrerelease } } } }"
        const val COMPARE_QUERY =
            "query(\$owner: String!, \$repo: String!, \$base: String!, \$head: String!) { " +
                "repository(owner: \$owner, name: \$repo) { " +
                "ref(qualifiedName: \$base) { compare(headRef: \$head) { aheadBy } } } }"
    }
}
