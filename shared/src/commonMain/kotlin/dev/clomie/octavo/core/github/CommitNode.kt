package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** GraphQL の `commits(last: 1)` から、最新のコミットのチェックを読む形。問い合わせには [FIELDS] を使う */
@Serializable
class CommitNode(
    private val commit: Commit,
) {
    @Serializable
    class Commit(
        val statusCheckRollup: Rollup? = null,
    )

    @Serializable
    class Rollup(
        val contexts: Nodes<CheckNode>,
    )

    internal val checks: Nodes<CheckNode>? get() = commit.statusCheckRollup?.contexts

    companion object {
        const val FIELDS =
            "nodes { commit { statusCheckRollup { " +
                "contexts(first: 100) { ${Nodes.PAGE_INFO} nodes { ${CheckNode.FIELDS} } } } } }"

        /** マージに必須のチェックかどうかも読む。問い合わせの変数に、PR の番号の `number` が要る */
        const val FIELDS_WITH_REQUIRED =
            "nodes { commit { statusCheckRollup { " +
                "contexts(first: 100) { ${Nodes.PAGE_INFO} nodes { ${CheckNode.FIELDS} " +
                "... on RequirableByPullRequest { isRequired(pullRequestNumber: \$number) } } } } } }"
    }
}

/** [pullId] の PR の、最新のコミットのすべてのチェック。1 ページに収まらなければ、[gitHub] から続きも読む */
suspend fun Last<CommitNode>.allChecks(
    gitHub: GitHubClient,
    pullId: String,
): List<CheckNode> = contexts.all { after -> gitHub.nextChecks(pullId, after) }

private val Last<CommitNode>.contexts: Nodes<CheckNode>
    get() = value?.checks ?: Nodes.none()

private suspend fun GitHubClient.nextChecks(
    pullId: String,
    after: String,
): Nodes<CheckNode> =
    graphql<NextChecksData>(NEXT_CHECKS_QUERY) {
        put("id", pullId)
        put("after", after)
    }.complete()
        .node.commits.contexts

@Serializable
private class NextChecksData(
    val node: NextChecksNode,
)

@Serializable
private class NextChecksNode(
    val commits: Last<CommitNode>,
)

private const val NEXT_CHECKS_QUERY = """
    query(${'$'}id: ID!, ${'$'}after: String!) {
      node(id: ${'$'}id) {
        ... on PullRequest {
          commits(last: 1) {
            nodes { commit { statusCheckRollup {
              contexts(first: 100, after: ${'$'}after) {
                ${Nodes.PAGE_INFO}
                nodes { ${CheckNode.FIELDS} ... on RequirableByPullRequest { isRequired(pullRequestId: ${'$'}id) } }
              }
            } } }
          }
        }
      }
    }
"""
