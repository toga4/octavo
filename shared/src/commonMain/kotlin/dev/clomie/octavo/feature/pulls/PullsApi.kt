package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.ReviewNode
import dev.clomie.octavo.core.github.ReviewRequestNode
import dev.clomie.octavo.core.github.ReviewThreadNode
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.graphql
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/** 一覧の 1 件 */
data class PullItem(
    val id: String,
    val ref: PullRequestRef,
    /** リポジトリを持つ organization か利用者 */
    val owner: Actor,
    val title: String,
    val isDraft: Boolean,
    val author: Actor,
    val reviewers: List<Reviewer>,
    val unresolvedThreads: PartialCount,
    val updatedAt: Instant,
) {
    /** 一覧は開いている PR だけを探すため、状態は Draft か Open である */
    val state: PullState get() = if (isDraft) PullState.Draft else PullState.Open
}

/** 一覧の 1 件のうち、GitHub が計算に時間をかける項目 */
data class PullStatus(
    val additions: Int,
    val deletions: Int,
    val checks: CheckSummary,
)

data class PullLists(
    val mine: List<PullItem>,
    val requested: List<PullItem>,
    /** 読めない PR があったときの、GitHub の説明 */
    val error: String? = null,
)

class PullsApi(
    private val gitHub: GitHubClient,
) {
    suspend fun lists(): PullLists =
        coroutineScope {
            val mine = async { search("author:@me") }
            val requested = async { search("review-requested:@me") }
            PullLists(
                mine = mine.await().items,
                requested = requested.await().items,
                error = mine.await().error ?: requested.await().error,
            )
        }

    /** [condition] に合う、開いている PR をすべて読む。組織がこのアプリを認めていない PR などは、読めずに [Found.error] が付く */
    private suspend fun search(condition: String): Found {
        var error: String? = null

        suspend fun page(after: String?): Nodes<ItemNode> {
            val response =
                gitHub.graphql<SearchData>(SEARCH_QUERY) {
                    put("query", "is:open is:pr archived:false $condition sort:updated-desc")
                    put("after", after)
                }
            error = error ?: response.error
            return response.readable.search
        }
        val items = page(after = null).all(::page).map(ItemNode::toItem)
        return Found(items, error)
    }

    private class Found(
        val items: List<PullItem>,
        val error: String?,
    )

    /** [ids] の PR の状態。読めない PR は、結果に含めない */
    suspend fun statuses(ids: List<String>): Map<String, PullStatus> {
        val data =
            gitHub
                .graphql<StatusesData>(STATUSES_QUERY) {
                    putJsonArray("ids") { ids.forEach(::add) }
                }.readable
        return data.nodes.filterNotNull().associate { it.id to it.toStatus(it.commits.allChecks(gitHub, it.id)) }
    }

    private companion object {
        const val SEARCH_QUERY = """
            query(${'$'}query: String!, ${'$'}after: String) {
              search(query: ${'$'}query, type: ISSUE, first: 50, after: ${'$'}after) {
                ${Nodes.PAGE_INFO}
                nodes {
                  ... on PullRequest {
                    id number title isDraft updatedAt
                    repository { name owner { ${ActorNode.FIELDS} } }
                    author { ${ActorNode.FIELDS} }
                    ${Reviewer.FIELDS}
                    ${ReviewThreadNode.FIELDS}
                  }
                }
              }
            }
        """

        const val STATUSES_QUERY = """
            query(${'$'}ids: [ID!]!) {
              nodes(ids: ${'$'}ids) {
                ... on PullRequest {
                  id additions deletions
                  commits(last: 1) { ${CommitNode.FIELDS} }
                }
              }
            }
        """
    }
}

@Serializable
private class SearchData(
    val search: Nodes<ItemNode>,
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
    val reviewRequests: Nodes<ReviewRequestNode>? = null,
    val latestOpinionatedReviews: Nodes<ReviewNode>? = null,
    val reviewThreads: Nodes<ReviewThreadNode>,
) {
    fun toItem(): PullItem {
        val owner = repository.owner.toActor()
        return PullItem(
            id = id,
            ref = PullRequestRef(owner.name, repository.name, number),
            owner = owner,
            title = title,
            isDraft = isDraft,
            author = author?.toActor() ?: Actor.Ghost,
            reviewers = Reviewer.of(reviewRequests, latestOpinionatedReviews),
            unresolvedThreads = ReviewThreadNode.countUnresolved(reviewThreads),
            updatedAt = updatedAt,
        )
    }
}

@Serializable
private class RepositoryNode(
    val name: String,
    val owner: ActorNode,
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
    val commits: Last<CommitNode>,
) {
    fun toStatus(checks: List<CheckNode>) =
        PullStatus(
            additions = additions,
            deletions = deletions,
            checks = CheckSummary.of(checks),
        )
}
