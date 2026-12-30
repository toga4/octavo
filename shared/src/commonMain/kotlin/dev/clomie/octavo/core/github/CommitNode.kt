package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.text.takeWhole
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 画面に見せる、コミットの SHA の先頭 */
fun String.shortCommit(): String = takeWhole(SHORT_LENGTH)

private const val SHORT_LENGTH = 7

/** GraphQL の `commits(last: 1)` から、最新のコミットのチェックを読む形。問い合わせには [FIELDS] を使う */
@Serializable
class CommitNode(
    private val commit: Commit,
) {
    @Serializable
    class Commit(
        val oid: String? = null,
        val statusCheckRollup: Rollup? = null,
        val checkSuites: Nodes<HeldRun.SuiteNode>? = null,
    )

    @Serializable
    class Rollup(
        val contexts: Nodes<CheckNode>,
    )

    internal val checks: Nodes<CheckNode>? get() = commit.statusCheckRollup?.contexts

    /** [FIELDS_WITH_REQUIRED] か [FIELDS_FOR_CHECKS_SCREEN] で読んだときの、承認を待っている実行 */
    val heldRuns: List<HeldRun> get() = HeldRun.of(commit.checkSuites)

    /** [FIELDS_FOR_CHECKS_SCREEN] で読んだときの、コミットの SHA */
    val oid: String? get() = commit.oid

    companion object {
        const val FIELDS =
            "nodes { commit { statusCheckRollup { " +
                "contexts(first: 100) { ${Nodes.COUNTED_PAGE_INFO} nodes { ${CheckNode.FIELDS} } } } } }"

        /** マージに必須のチェックかどうかと、承認を待っている実行も読む。問い合わせの変数に、PR の番号の `number` が要る */
        const val FIELDS_WITH_REQUIRED =
            "nodes { commit { statusCheckRollup { " +
                "contexts(first: 100) { ${Nodes.COUNTED_PAGE_INFO} nodes { ${CheckNode.FIELDS} " +
                "... on RequirableByPullRequest { isRequired(pullRequestNumber: \$number) } } } } ${HeldRun.FIELDS} } }"

        /** CI の結果の画面用。[FIELDS_WITH_REQUIRED] に、コミットの SHA と [CheckNode.DETAIL_FIELDS] を足す。同じ変数が要る */
        const val FIELDS_FOR_CHECKS_SCREEN =
            "nodes { commit { oid statusCheckRollup { " +
                "contexts(first: 100) { ${Nodes.COUNTED_PAGE_INFO} nodes { ${CheckNode.DETAIL_FIELDS} " +
                "... on RequirableByPullRequest { isRequired(pullRequestNumber: \$number) } } } } ${HeldRun.FIELDS} } }"
    }
}

/**
 * [pullId] の PR の、最新のコミットのすべてのチェック。1 ページに収まらなければ、[gitHub] から続きも読む。
 *
 * 最初のページを読んだ問い合わせの項目に合わせて、続きの [fields] を渡す。
 */
suspend fun Last<CommitNode>.allChecks(
    gitHub: GitHubClient,
    pullId: String,
    fields: String = CheckNode.FIELDS,
): List<CheckNode> = contexts.all { after -> gitHub.nextChecks(pullId, after, fields) }

/** 1 ページ目のチェックだけで数えた CI の結果 */
fun Last<CommitNode>.firstChecks(): CheckSummary = contexts.summarizeFirstPage()

private fun Nodes<CheckNode>.summarizeFirstPage() = CheckSummary.of(firstPage()).copy(isPartial = next != null)

private val Last<CommitNode>.contexts: Nodes<CheckNode>
    get() = value?.checks ?: Nodes.none()

private suspend fun GitHubClient.nextChecks(
    pullId: String,
    after: String,
    fields: String,
): Nodes<CheckNode> =
    graphql<NextChecksData>(nextChecksQuery(fields)) {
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

private fun nextChecksQuery(fields: String) =
    $$"""
    query($id: ID!, $after: String!) {
      node(id: $id) {
        ... on PullRequest {
          commits(last: 1) {
            nodes { commit { statusCheckRollup {
              contexts(first: 100, after: $after) {
                $${Nodes.PAGE_INFO}
                nodes { $$fields ... on RequirableByPullRequest { isRequired(pullRequestId: $id) } }
              }
            } } }
          }
        }
      }
    }
    """

/** GraphQL の `Commit` から、そのコミットのチェックを読む形。問い合わせには [FIELDS] を使う */
@Serializable
class CheckedCommitNode(
    val id: String,
    /** 問い合わせに `oid` を足したときの、コミットの SHA */
    val oid: String? = null,
    private val statusCheckRollup: CommitNode.Rollup? = null,
) {
    /**
     * すべてのチェック。1 ページに収まらなければ、[gitHub] から続きも読む。
     *
     * 最初のページを読んだ問い合わせの項目に合わせて、続きの [fields] を渡す。
     */
    suspend fun allChecks(
        gitHub: GitHubClient,
        fields: String = CheckNode.FIELDS,
    ): List<CheckNode> =
        contexts.all { after ->
            gitHub
                .graphql<CheckedCommitData>(nextCommitChecksQuery(fields)) {
                    put("id", id)
                    put("after", after)
                }.complete()
                .node.contexts
        }

    /** 1 ページ目のチェックだけで数えた CI の結果。すべてを読むと、一覧に並べるコミットの数だけ問い合わせが増える */
    fun firstChecks(): CheckSummary = contexts.summarizeFirstPage()

    private val contexts: Nodes<CheckNode> get() = statusCheckRollup?.contexts ?: Nodes.none()

    companion object {
        const val FIELDS =
            "id statusCheckRollup { contexts(first: 100) { ${Nodes.COUNTED_PAGE_INFO} nodes { ${CheckNode.FIELDS} } } }"

        /** CI の結果の画面用 */
        const val DETAIL_FIELDS =
            "id statusCheckRollup { contexts(first: 100) { ${Nodes.COUNTED_PAGE_INFO} nodes { ${CheckNode.DETAIL_FIELDS} } } }"
    }
}

@Serializable
private class CheckedCommitData(
    val node: CheckedCommitNode,
)

private fun nextCommitChecksQuery(fields: String) =
    $$"""
    query($id: ID!, $after: String!) {
      node(id: $id) {
        ... on Commit {
          id
          statusCheckRollup {
            contexts(first: 100, after: $after) { $${Nodes.PAGE_INFO} nodes { $$fields } }
          }
        }
      }
    }
"""
