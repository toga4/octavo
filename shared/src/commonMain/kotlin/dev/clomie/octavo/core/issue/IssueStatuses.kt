package dev.clomie.octavo.core.issue

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.reference.readItems
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.putJsonArray

/**
 * [ids] の Issue の細かい状態。GitHub が状態を付けていない Issue は、結果に含めない。
 *
 * public preview の API なので、読めなければ、すべて含めない。
 */
suspend fun GitHubClient.issueStatuses(ids: List<String>): Map<String, IssueStatus> =
    orNone {
        graphql<StatusesData>(STATUSES_QUERY) { putJsonArray("ids") { ids.forEach(::add) } }
            .readable.nodes
            .filterNotNull()
            .mapNotNull { node -> node.toStatus()?.let { node.id to it } }
            .toMap()
    }

/** [references] のうち、Issue の細かい状態。PR は、結果に含めない。ほかは [issueStatuses] と同じである */
suspend fun GitHubClient.issueStatusesOf(
    references: Collection<MarkdownReference>,
): Map<MarkdownReference, IssueStatus> =
    orNone {
        readItems<StatusNode>(references, STATUS)
            .mapNotNull { (reference, node) -> node.toStatus()?.let { reference to it } }
            .toMap()
    }

private inline fun <K> orNone(read: () -> Map<K, IssueStatus>): Map<K, IssueStatus> =
    try {
        read()
    } catch (_: GitHubException.Refused) {
        emptyMap()
    } catch (_: GitHubException.Unreadable) {
        emptyMap()
    }

private const val STATUS =
    "... on Issue { id status { ${IssueStatusNode.FIELDS} } " +
        "repository { planningStatuses(first: 100) { ${Nodes.PAGE_INFO} nodes { ${IssueStatusNode.FIELDS} } } } }"

private const val STATUSES_QUERY = $$"""
    query($ids: [ID!]!) { nodes(ids: $ids) { $$STATUS } }
"""

@Serializable
private class StatusesData(
    val nodes: List<StatusNode?>,
)

@Serializable
private class StatusNode(
    // PR では、どの項目も届かない
    val id: String = "",
    private val status: IssueStatusNode? = null,
    private val repository: StatusRepositoryNode? = null,
) {
    fun toStatus(): IssueStatus? = status?.toStatus(repository?.planningStatuses?.firstPage().orEmpty())
}

@Serializable
private class StatusRepositoryNode(
    val planningStatuses: Nodes<IssueStatusNode>? = null,
)
