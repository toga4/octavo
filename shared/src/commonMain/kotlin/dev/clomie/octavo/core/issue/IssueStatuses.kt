package dev.clomie.octavo.core.issue

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.putJsonArray

/**
 * [ids] の Issue の細かい状態。GitHub が状態を付けていない Issue は、結果に含めない。
 *
 * public preview の API なので、読めなければ、すべて含めない。
 */
suspend fun GitHubClient.issueStatuses(ids: List<String>): Map<String, IssueStatus> =
    try {
        graphql<StatusesData>(STATUSES_QUERY) { putJsonArray("ids") { ids.forEach(::add) } }
            .readable.nodes
            .filterNotNull()
            .mapNotNull { node -> node.toStatus()?.let { node.id to it } }
            .toMap()
    } catch (_: GitHubException.Refused) {
        emptyMap()
    } catch (_: GitHubException.Unreadable) {
        emptyMap()
    }

private const val STATUSES_QUERY = """
    query(${'$'}ids: [ID!]!) {
      nodes(ids: ${'$'}ids) {
        ... on Issue {
          id
          status { ${IssueStatusNode.FIELDS} }
          repository { planningStatuses(first: 100) { ${Nodes.PAGE_INFO} nodes { ${IssueStatusNode.FIELDS} } } }
        }
      }
    }
"""

@Serializable
private class StatusesData(
    val nodes: List<StatusNode?>,
)

@Serializable
private class StatusNode(
    val id: String,
    private val status: IssueStatusNode? = null,
    private val repository: StatusRepositoryNode,
) {
    fun toStatus(): IssueStatus? = status?.toStatus(repository.planningStatuses?.firstPage().orEmpty())
}

@Serializable
private class StatusRepositoryNode(
    val planningStatuses: Nodes<IssueStatusNode>? = null,
)
