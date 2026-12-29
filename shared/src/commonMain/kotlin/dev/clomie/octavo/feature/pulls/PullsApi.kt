package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.checks.CheckedRow
import dev.clomie.octavo.core.checks.read
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.Found
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.ReviewNode
import dev.clomie.octavo.core.github.ReviewRequestNode
import dev.clomie.octavo.core.github.ReviewThreadNode
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.firstChecks
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.search
import dev.clomie.octavo.core.github.searchPage
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.listing.ListedItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/** 一覧の 1 件 */
data class PullItem(
    override val id: String,
    override val ref: PullRequestRef,
    override val owner: Actor,
    override val title: String,
    val state: PullState,
    val author: Actor,
    val reviewers: List<Reviewer>,
    val unresolvedThreads: PartialCount,
    val updatedAt: Instant,
    val labels: List<Label> = emptyList(),
) : ListedItem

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
                mine = mine.await().items.map(ItemNode::toItem),
                requested = requested.await().items.map(ItemNode::toItem),
                error = mine.await().error ?: requested.await().error,
            ).also { gitHub.titles.remember(it.mine + it.requested) }
        }

    /** [condition] に合う、開いている PR をすべて読む */
    private suspend fun search(condition: String): Found<ItemNode> = gitHub.search("is:open is:pr $condition", FIELDS)

    /** 検索の [query] に合う PR のうち、[after] の次のページ */
    suspend fun page(
        query: String,
        after: String?,
    ): FoundPage<PullItem> =
        gitHub
            .searchPage<ItemNode>(query, FIELDS, after)
            .map(ItemNode::toItem)
            .also { gitHub.titles.remember(it.nodes.firstPage()) }

    /** [ids] の PR の状態を、読めたものから [onRead] に渡す。[known] は、前に読んだ状態を見せている PR である。読めない PR は渡さない */
    suspend fun statuses(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, PullStatus>) -> Unit,
    ) = gitHub
        .graphql<StatusesData>(STATUSES_QUERY) { putJsonArray("ids") { ids.forEach(::add) } }
        .readable
        .nodes
        .filterNotNull()
        .map { it.toRow(gitHub) }
        .read(known, onRead)

    companion object {
        /** [statuses] に 1 回で渡す数。多いと、GitHub が時間切れで失敗することがある */
        internal const val STATUS_CHUNK = 10
        private const val FIELDS = "... on PullRequest { ${ItemNode.FIELDS} }"
        private const val STATUSES_QUERY = $$"""
            query($ids: [ID!]!) {
              nodes(ids: $ids) {
                ... on PullRequest {
                  id additions deletions
                  commits(last: 1) { $${CommitNode.FIELDS} }
                }
              }
            }
        """
    }
}

@Serializable
private class ItemNode(
    val id: String,
    val number: Int,
    val title: String,
    val state: String,
    val isDraft: Boolean,
    val updatedAt: Instant,
    val repository: RepositoryNode,
    val author: ActorNode? = null,
    val reviewRequests: Nodes<ReviewRequestNode>? = null,
    val latestOpinionatedReviews: Nodes<ReviewNode>? = null,
    val latestReviews: Nodes<ReviewNode>? = null,
    val reviewThreads: Nodes<ReviewThreadNode>,
    val labels: Nodes<LabelNode>? = null,
) {
    fun toItem(): PullItem {
        val owner = repository.owner.toActor()
        return PullItem(
            id = id,
            ref = PullRequestRef(owner.name, repository.name, number),
            owner = owner,
            title = title,
            state = PullState.of(state, isDraft),
            author = author?.toActor() ?: Actor.Ghost,
            reviewers =
                Reviewer.of(
                    reviewRequests,
                    latestOpinionatedReviews,
                    latestReviews,
                    author?.toActor() ?: Actor.Ghost,
                ),
            unresolvedThreads = ReviewThreadNode.countUnresolved(reviewThreads),
            updatedAt = updatedAt,
            labels = LabelNode.toLabels(labels),
        )
    }

    companion object {
        const val FIELDS =
            "id number title state isDraft updatedAt ${RepositoryNode.FIELDS} author { ${ActorNode.FIELDS} } " +
                "${Reviewer.FIELDS} ${ReviewThreadNode.FIELDS} ${LabelNode.FIELDS}"
    }
}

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
    fun toRow(gitHub: GitHubClient) =
        CheckedRow(
            id,
            commits.firstChecks(),
            readAllChecks = { commits.allChecks(gitHub, id) },
            toStatus = { checks -> PullStatus(additions, deletions, checks) },
        )
}
