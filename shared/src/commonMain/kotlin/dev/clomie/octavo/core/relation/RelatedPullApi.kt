package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.query.toSearchGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** Issue とつなぐ PR の候補を探す */
class RelatedPullApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [ref] と同じリポジトリの、最近作った PR と、題名か番号が [word] に合う PR。新しい順に並べる。
     *
     * 最近の PR も渡すのは、[RelatedIssueApi.candidates] と同じ理由である。
     */
    suspend fun candidates(
        ref: ItemRef,
        word: String,
    ): List<RelatedPull> {
        val found =
            gitHub
                .graphql<PullsData>(CANDIDATES_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("search", "repo:${ref.owner}/${ref.repo} is:pr in:title ${word.toSearchGroup()}")
                    put("hasWord", word.isNotEmpty())
                }.complete()
        val pulls = found.repository.pullRequests.firstPage() + found.search?.firstPage().orEmpty()
        return pulls.map { it.toRelated() }.distinctBy { it.id }.sortedByDescending { it.ref.number }
    }

    private companion object {
        const val CANDIDATES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}search: String!, ${'$'}hasWord: Boolean!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequests(first: 50, orderBy: {field: CREATED_AT, direction: DESC}) {
                  ${Nodes.PAGE_INFO} nodes { ${RelatedPullNode.FIELDS} }
                }
              }
              search(query: ${'$'}search, type: ISSUE_ADVANCED, first: 30) @include(if: ${'$'}hasWord) {
                ${Nodes.PAGE_INFO} nodes { ... on PullRequest { ${RelatedPullNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class PullsData(
    val repository: PullsRepositoryNode,
    val search: Nodes<RelatedPullNode>? = null,
)

@Serializable
private class PullsRepositoryNode(
    val pullRequests: Nodes<RelatedPullNode>,
)
