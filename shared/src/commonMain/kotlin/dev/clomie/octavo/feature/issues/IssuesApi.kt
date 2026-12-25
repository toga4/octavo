package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Found
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.search
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.listing.ListedItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** 一覧の 1 件。一覧は、開いている Issue だけを探す */
data class IssueItem(
    override val id: String,
    override val ref: IssueRef,
    override val owner: Actor,
    val title: String,
    val assignees: List<Actor>,
    val subIssues: SubIssueCount,
    /** つながっている、開いている PR の番号 */
    val pulls: List<Int>,
    val comments: Int,
    val updatedAt: Instant,
) : ListedItem

data class SubIssueCount(
    val closed: Int,
    val total: Int,
)

data class IssueLists(
    val assigned: List<IssueItem>,
    val created: List<IssueItem>,
    /** 読めない Issue があったときの、GitHub の説明 */
    val error: String? = null,
)

class IssuesApi(
    private val gitHub: GitHubClient,
) {
    suspend fun lists(): IssueLists =
        coroutineScope {
            val assigned = async { search("assignee:@me") }
            val created = async { search("author:@me") }
            IssueLists(
                assigned = assigned.await().items.map(ItemNode::toItem),
                created = created.await().items.map(ItemNode::toItem),
                error = assigned.await().error ?: created.await().error,
            )
        }

    /** [condition] に合う、開いている Issue をすべて読む */
    private suspend fun search(condition: String): Found<ItemNode> =
        gitHub.search("is:open is:issue $condition", "... on Issue { ${ItemNode.FIELDS} }", ItemNode.serializer())

    suspend fun statuses(ids: List<String>): Map<String, IssueStatus> = gitHub.issueStatuses(ids)
}

@Serializable
private class ItemNode(
    val id: String,
    val number: Int,
    val title: String,
    val updatedAt: Instant,
    val repository: RepositoryNode,
    val assignees: Nodes<ActorNode>? = null,
    val subIssuesSummary: SubIssuesNode,
    val closedByPullRequestsReferences: Nodes<PullNode>? = null,
    val comments: CountNode,
) {
    fun toItem(): IssueItem {
        val owner = repository.owner.toActor()
        return IssueItem(
            id = id,
            ref = IssueRef(owner.name, repository.name, number),
            owner = owner,
            title = title,
            // 1 行に並べても読めないほど多い分は、捨てる
            assignees = assignees?.firstPage().orEmpty().map { it.toActor() },
            subIssues = SubIssueCount(closed = subIssuesSummary.completed, total = subIssuesSummary.total),
            pulls = closedByPullRequestsReferences?.firstPage().orEmpty().map { it.number },
            comments = comments.totalCount,
            updatedAt = updatedAt,
        )
    }

    companion object {
        const val FIELDS =
            "id number title updatedAt ${RepositoryNode.FIELDS} " +
                "assignees(first: 10) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.FIELDS} } } " +
                "subIssuesSummary { total completed } " +
                "closedByPullRequestsReferences(first: 10) { ${Nodes.PAGE_INFO} nodes { number } } " +
                "comments { totalCount }"
    }
}

@Serializable
private class SubIssuesNode(
    val total: Int,
    val completed: Int,
)

@Serializable
private class PullNode(
    val number: Int,
)

@Serializable
private class CountNode(
    val totalCount: Int,
)
