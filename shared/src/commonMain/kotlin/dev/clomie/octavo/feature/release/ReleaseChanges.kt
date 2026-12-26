package dev.clomie.octavo.feature.release

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 前の版からの変更 */
data class ReleaseChanges(
    val previous: String,
    /** 前の版の後に足したコミットの数 */
    val commits: Int,
    /** GitHub の Web で差分を見る場所 */
    val url: String,
)

class ReleaseChangesApi(
    private val gitHub: GitHubClient,
) {
    /** [ref] と、その前の版を比べる。前の版が無いか、新しいものから数えて [RECENT] 件より古ければ null */
    suspend fun load(ref: ReleaseRef): ReleaseChanges? {
        val recent =
            gitHub
                .graphql<RecentData>(RECENT_QUERY) {
                    put("owner", ref.repository.owner)
                    put("repo", ref.repository.name)
                }.complete()
                .repository.releases.nodes
        val previous = recent.previousOf(ref.tag) ?: return null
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
        return ReleaseChanges(previous, comparison.aheadBy, ref.compareUrl(previous))
    }

    /** 正式な版は、試しの版を飛ばして、前の正式な版と比べる */
    private fun List<RecentNode>.previousOf(tag: String): String? {
        val published = filter { !it.isDraft }
        val index = published.indexOfFirst { it.tagName == tag }
        if (index < 0) return null
        return published.drop(index + 1).firstOrNull { published[index].isPrerelease || !it.isPrerelease }?.tagName
    }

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
