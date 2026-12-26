package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.issueStatuses
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** PR と Issue に起きた、コメント以外の出来事を読む */
class TimelineApi(
    private val gitHub: GitHubClient,
) {
    /** 起きた順に返す。コミットは、書いた日時ではなく、PR に加わった順に並ぶ */
    suspend fun load(ref: ItemRef): ActivityList {
        val query = Query.of(ref)
        val errors = mutableListOf<String>()
        val nodes =
            page(ref, query, after = null, errors)
                .all { after -> page(ref, query, after, errors) }
                .withoutClosingByMerge()
        val statuses = statusesOf(nodes)
        return ActivityList(nodes.mapNotNull { query.toActivity(it, ref, statuses) }, errors.firstOrNull())
    }

    /** 見る権限の無いリポジトリの PR や Issue を指す出来事は、GitHub が読めないと答える。残りの出来事は見せる */
    private suspend fun page(
        ref: ItemRef,
        query: Query,
        after: String?,
        errors: MutableList<String>,
    ): Nodes<ActivityNode> {
        val response =
            gitHub.graphql<TimelineData>(query.text) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }
        response.error?.let(errors::add)
        return response.readable.repository.item.timelineItems
    }

    private suspend fun statusesOf(nodes: List<ActivityNode>): Map<String, IssueStatus> =
        nodes
            .flatMap { it.items }
            .filter { it.issueState != null }
            .map { it.id }
            .distinct()
            .chunked(MAX_ISSUES)
            .fold(emptyMap()) { statuses, ids -> statuses + gitHub.issueStatuses(ids) }

    /** マージした PR には、マージと同時に閉じた出来事も付く */
    private fun List<ActivityNode>.withoutClosingByMerge(): List<ActivityNode> {
        if (none { it.type == "MergedEvent" }) return this
        val closing = lastOrNull { it.type == "ClosedEvent" }
        return filter { it !== closing }
    }

    private class Query(
        item: String,
        types: List<ActivityType>,
    ) {
        private val types = types.associateBy { it.name }

        val text =
            """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                item: $item(number: ${'$'}number) {
                  timelineItems(first: 100, after: ${'$'}after, itemTypes: [${types.joinToString { it.filter }}]) {
                    ${Nodes.PAGE_INFO}
                    nodes { __typename ${types.joinToString(" ") { it.selection }} }
                  }
                }
              }
            }
            """

        /** [ref] の PR か Issue に起きた出来事。見せないものは null にする */
        fun toActivity(
            node: ActivityNode,
            ref: ItemRef,
            statuses: Map<String, IssueStatus>,
        ): Activity? {
            val change = types[node.type]?.read(node) ?: return null
            val items = node.items.mapNotNull { it.toItem(statuses) }.filterNot { it.ref.isSameAs(ref) }
            return Activity(node.id, node.at ?: return null, node.author, listOf(change.copy(items = items)))
        }

        companion object {
            private val Pull = Query("pullRequest", ActivityType.Shared + ActivityType.PullOnly)
            private val Issue = Query("issue", ActivityType.Shared + ActivityType.IssueOnly)

            fun of(ref: ItemRef) =
                when (ref) {
                    is PullRequestRef -> Pull
                    is IssueRef -> Issue
                }
        }
    }

    private companion object {
        /** 1 度に状態を読む Issue の数。GitHub は、これより多い ID を受け付けない */
        const val MAX_ISSUES = 100
    }
}

data class ActivityList(
    /** 起きた順 */
    val activities: List<Activity>,
    /** 読めない出来事があったときの、GitHub の説明 */
    val error: String? = null,
)

@Serializable
private class TimelineData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    val item: ItemNode,
)

@Serializable
private class ItemNode(
    val timelineItems: Nodes<ActivityNode>,
)
