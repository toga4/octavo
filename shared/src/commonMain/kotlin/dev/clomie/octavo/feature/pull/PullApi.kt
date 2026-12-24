package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.ReviewNode
import dev.clomie.octavo.core.github.ReviewRequestNode
import dev.clomie.octavo.core.github.Reviewer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.put
import kotlin.time.Instant

data class Pull(
    val id: String,
    val ref: PullRequestRef,
    val title: String,
    val body: String,
    val state: PullState,
    val author: Actor,
    val createdAt: Instant,
    val head: String,
    val base: String,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val checks: CheckSummary,
    val reviewers: List<Reviewer>,
    /** レビューの承認が要らないときは null */
    val isReviewSatisfied: Boolean?,
    val unresolvedThreads: Int,
    val commits: Int,
    val committedAt: Instant?,
    val labels: List<String>,
    val canChangeState: Boolean,
)

enum class PullState { Draft, Open, Merged, Closed }

/** PR の状態を変える操作 */
enum class PullAction(
    internal val mutation: String,
) {
    Ready("markPullRequestReadyForReview"),
    ConvertToDraft("convertPullRequestToDraft"),
    Close("closePullRequest"),
    Reopen("reopenPullRequest"),
}

val PullState.actions: List<PullAction>
    get() =
        when (this) {
            PullState.Draft -> listOf(PullAction.Ready, PullAction.Close)
            PullState.Open -> listOf(PullAction.ConvertToDraft, PullAction.Close)
            PullState.Closed -> listOf(PullAction.Reopen)
            PullState.Merged -> emptyList()
        }

class PullApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: PullRequestRef): Pull {
        val checks = mutableListOf<CheckNode>()
        var after: String? = null
        while (true) {
            val node =
                gitHub
                    .graphql<PullData>(PULL_QUERY, allowPartial = true) {
                        put("owner", ref.owner)
                        put("repo", ref.repo)
                        put("number", ref.number)
                        put("after", after)
                    }.repository.pullRequest
            val contexts =
                node.lastCommit.values
                    .firstOrNull()
                    ?.commit
                    ?.statusCheckRollup
                    ?.contexts
            checks += contexts?.values.orEmpty()
            if (contexts?.pageInfo?.hasNextPage != true) return node.toPull(ref, CheckSummary.of(checks))
            after = contexts.pageInfo.endCursor
        }
    }

    suspend fun perform(
        action: PullAction,
        pull: Pull,
    ) {
        gitHub.graphql<Map<String, JsonElement>>(
            "mutation(\$id: ID!) { ${action.mutation}(input: {pullRequestId: \$id}) { clientMutationId } }",
        ) { put("id", pull.id) }
    }

    private companion object {
        const val PULL_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id title body state isDraft createdAt additions deletions changedFiles
                  headRefName baseRefName reviewDecision viewerCanUpdate
                  author { ${ActorNode.FIELDS} }
                  ${Reviewer.FIELDS}
                  reviewThreads(first: 100) { nodes { isResolved } }
                  labels(first: 20) { nodes { name } }
                  commits { totalCount }
                  lastCommit: commits(last: 1) {
                    nodes {
                      commit {
                        committedDate
                        statusCheckRollup {
                          contexts(first: 100, after: ${'$'}after) {
                            pageInfo { hasNextPage endCursor }
                            nodes {
                              ${CheckNode.FIELDS}
                              ... on RequirableByPullRequest { isRequired(pullRequestNumber: ${'$'}number) }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class PullData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    val pullRequest: PullNode,
)

@Serializable
private class PullNode(
    val id: String,
    val title: String,
    val body: String,
    val state: String,
    val isDraft: Boolean,
    val createdAt: Instant,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val headRefName: String,
    val baseRefName: String,
    val reviewDecision: String? = null,
    val viewerCanUpdate: Boolean,
    val author: ActorNode? = null,
    val reviewRequests: Nodes<ReviewRequestNode> = Nodes(),
    val latestOpinionatedReviews: Nodes<ReviewNode> = Nodes(),
    val reviewThreads: Nodes<ThreadNode> = Nodes(),
    val labels: Nodes<LabelNode> = Nodes(),
    val commits: Count,
    val lastCommit: Nodes<CommitNode>,
) {
    fun toPull(
        ref: PullRequestRef,
        checks: CheckSummary,
    ) = Pull(
        id = id,
        ref = ref,
        title = title,
        body = body,
        state =
            when {
                state == "MERGED" -> PullState.Merged
                state == "CLOSED" -> PullState.Closed
                isDraft -> PullState.Draft
                else -> PullState.Open
            },
        author = author?.toActor() ?: Actor.Ghost,
        createdAt = createdAt,
        head = headRefName,
        base = baseRefName,
        additions = additions,
        deletions = deletions,
        changedFiles = changedFiles,
        checks = checks,
        reviewers = Reviewer.of(reviewRequests, latestOpinionatedReviews),
        isReviewSatisfied = reviewDecision?.let { it == "APPROVED" },
        unresolvedThreads = reviewThreads.values.count { !it.isResolved },
        commits = commits.totalCount,
        committedAt =
            lastCommit.values
                .firstOrNull()
                ?.commit
                ?.committedDate,
        labels = labels.values.map { it.name },
        canChangeState = viewerCanUpdate,
    )
}

@Serializable
private class ThreadNode(
    val isResolved: Boolean,
)

@Serializable
private class LabelNode(
    val name: String,
)

@Serializable
private class Count(
    val totalCount: Int,
)
