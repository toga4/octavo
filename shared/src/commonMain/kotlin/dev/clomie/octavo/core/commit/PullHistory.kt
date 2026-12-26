package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** PR と、そのすべてのコミット */
class PullHistory(
    val headCommit: String,
    /** 新しい順 */
    val commits: List<Commit>,
) {
    /** [commit] より後のコミットが 1 つだけなら、そのコミット */
    fun onlyCommitAfter(commit: String?): String? =
        commits.firstOrNull()?.sha?.takeIf { commit != null && commits.getOrNull(1)?.sha == commit }
}

class PullHistoryApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: PullRequestRef): PullHistory {
        val pull = page(ref, after = null)
        val commits = pull.commits.all { after -> page(ref, after).commits }
        return PullHistory(pull.headRefOid, commits.map { it.commit.toCommit() }.asReversed())
    }

    private suspend fun page(
        ref: PullRequestRef,
        after: String?,
    ): CommitsPull =
        gitHub
            .graphql<CommitsData>(COMMITS_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest

    private companion object {
        const val COMMITS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  headRefOid
                  commits(first: 100, after: ${'$'}after) {
                    ${Nodes.PAGE_INFO}
                    nodes {
                      commit { ${CommitItemNode.FIELDS} }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class CommitsData(
    val repository: CommitsRepository,
)

@Serializable
private class CommitsRepository(
    val pullRequest: CommitsPull,
)

@Serializable
private class CommitsPull(
    val headRefOid: String,
    val commits: Nodes<PullCommitNode>,
)

@Serializable
private class PullCommitNode(
    val commit: CommitItemNode,
)
