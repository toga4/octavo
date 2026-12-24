package dev.clomie.octavo.feature.pulls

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
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/** 一覧の 1 件 */
data class PullItem(
    val id: String,
    val ref: PullRequestRef,
    val title: String,
    val isDraft: Boolean,
    val author: Actor,
    val reviewers: List<Reviewer>,
    val unresolvedThreads: Int,
    val updatedAt: Instant,
)

/** 一覧の 1 件のうち、GitHub が計算に時間をかける項目 */
data class PullStatus(
    val additions: Int,
    val deletions: Int,
    val isMergeable: Boolean,
    val checks: CheckSummary,
)

data class PullLists(
    val mine: List<PullItem>,
    val requested: List<PullItem>,
)

class PullsApi(
    private val gitHub: GitHubClient,
) {
    suspend fun lists(): PullLists {
        // 読む権限の無い組織の PR が混ざっていても、読める PR は表示する
        val data =
            gitHub
                .graphql<ListsData>(LISTS_QUERY) {
                    put("mine", "is:open is:pr archived:false author:@me sort:updated-desc")
                    put("requested", "is:open is:pr archived:false review-requested:@me sort:updated-desc")
                }.readable()
        return PullLists(
            mine = data.mine.values.map(ItemNode::toItem),
            requested = data.requested.values.map(ItemNode::toItem),
        )
    }

    suspend fun statuses(ids: List<String>): Map<String, PullStatus> {
        val data =
            gitHub
                .graphql<StatusesData>(STATUSES_QUERY) {
                    putJsonArray("ids") { ids.forEach(::add) }
                }.readable()
        return data.nodes.filterNotNull().associate { it.id to it.toStatus() }
    }

    private companion object {
        const val LISTS_QUERY = """
            query(${'$'}mine: String!, ${'$'}requested: String!) {
              mine: search(query: ${'$'}mine, type: ISSUE, first: 50) { nodes { ...Item } }
              requested: search(query: ${'$'}requested, type: ISSUE, first: 50) { nodes { ...Item } }
            }
            fragment Item on PullRequest {
              id number title isDraft updatedAt
              repository { name owner { login } }
              author { ${ActorNode.FIELDS} }
              ${Reviewer.FIELDS}
              reviewThreads(first: 100) { nodes { isResolved } }
            }
        """

        const val STATUSES_QUERY = """
            query(${'$'}ids: [ID!]!) {
              nodes(ids: ${'$'}ids) {
                ... on PullRequest {
                  id additions deletions mergeStateStatus
                  commits(last: 1) {
                    nodes { commit { statusCheckRollup { contexts(first: 100) { nodes { ${CheckNode.FIELDS} } } } } }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class ListsData(
    val mine: Nodes<ItemNode>,
    val requested: Nodes<ItemNode>,
)

@Serializable
private class ItemNode(
    val id: String,
    val number: Int,
    val title: String,
    val isDraft: Boolean,
    val updatedAt: Instant,
    val repository: RepositoryNode,
    val author: ActorNode? = null,
    val reviewRequests: Nodes<ReviewRequestNode> = Nodes(),
    val latestOpinionatedReviews: Nodes<ReviewNode> = Nodes(),
    val reviewThreads: Nodes<ThreadNode> = Nodes(),
) {
    fun toItem() =
        PullItem(
            id = id,
            ref = PullRequestRef(repository.owner.login, repository.name, number),
            title = title,
            isDraft = isDraft,
            author = author?.toActor() ?: Actor.Ghost,
            reviewers = Reviewer.of(reviewRequests, latestOpinionatedReviews),
            unresolvedThreads = reviewThreads.values.count { !it.isResolved },
            updatedAt = updatedAt,
        )
}

@Serializable
private class RepositoryNode(
    val name: String,
    val owner: OwnerNode,
)

@Serializable
private class OwnerNode(
    val login: String,
)

@Serializable
private class ThreadNode(
    val isResolved: Boolean,
)

@Serializable
private class StatusesData(
    val nodes: List<StatusNode?>,
)

@Serializable
private class StatusNode(
    val id: String,
    val additions: Int,
    val deletions: Int,
    val mergeStateStatus: String,
    val commits: Nodes<CommitNode>,
) {
    fun toStatus() =
        PullStatus(
            additions = additions,
            deletions = deletions,
            isMergeable = mergeStateStatus == "CLEAN" || mergeStateStatus == "HAS_HOOKS",
            checks =
                CheckSummary.of(
                    commits.values
                        .firstOrNull()
                        ?.commit
                        ?.statusCheckRollup
                        ?.contexts
                        ?.values
                        .orEmpty(),
                ),
        )
}
