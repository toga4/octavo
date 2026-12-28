package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.settings.ActivityOrder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** PR と Issue に起きた出来事を読む */
class TimelineApi(
    private val gitHub: GitHubClient,
) {
    /** コメント以外の出来事を、起きた順にすべて読む。コミットは、書いた日時ではなく、PR に加わった順に並ぶ */
    suspend fun load(ref: PullRequestRef): ActivityList {
        val errors = mutableListOf<String>()
        val all =
            read(ref, Query.Pull, after = null, errors)
                .timelineItems
                .all { after -> read(ref, Query.Pull, after, errors).timelineItems }
        val nodes = all.withoutClosingByMerge()
        val statuses = statusesOf(nodes)
        val hidden = (all - nodes.toSet()).map { it.id }
        val activities =
            nodes.mapNotNull { node ->
                val activity = node.toActivity(ref, Query.Pull, statuses)
                // マージと同時に閉じた出来事を指すリンクでは、マージを見せる
                if (node.type == "MergedEvent") activity?.copy(names = activity.names + hidden) else activity
            }
        return ActivityList(activities, errors.firstOrNull())
    }

    /** URL の `#event-` に続く番号 [event] の出来事の ID */
    suspend fun eventId(
        ref: ItemRef,
        event: Long,
    ): String = gitHub.get<EventNode>("repos", ref.owner, ref.repo, "issues", "events", "$event").nodeId

    /** コメントと出来事を、[order] の順に、[after] の次から 1 ページ読む */
    suspend fun page(
        ref: IssueRef,
        order: ActivityOrder,
        after: String?,
    ): TimelinePage {
        val query = if (order == ActivityOrder.NewestFirst) Query.IssueFromLast else Query.IssueFromFirst
        val errors = mutableListOf<String>()
        val item = read(ref, query, after, errors)
        val statuses = statusesOf(item.timelineItems.firstPage())
        val entries = item.timelineItems.mapNotNull { it.toEntry(ref, query, statuses) }
        return TimelinePage(
            // GitHub は、後ろから読んだページの中も、起きた順に並べる
            entries = if (order == ActivityOrder.NewestFirst) entries.reversed() else entries,
            commentCount = item.comments?.totalCount ?: 0,
            error = errors.firstOrNull(),
        )
    }

    /** 見る権限の無いリポジトリの PR や Issue を指す出来事は、GitHub が読めないと答える。残りの出来事は見せる */
    private suspend fun read(
        ref: ItemRef,
        query: Query,
        after: String?,
        errors: MutableList<String>,
    ): ItemNode {
        val response =
            gitHub.graphql<TimelineData>(query.text) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }
        response.error?.let(errors::add)
        return response.readable.repository.item
    }

    private suspend fun statusesOf(nodes: List<ActivityNode>): Map<String, IssueStatus> =
        nodes
            .flatMap { it.items }
            .filter { it.issueState != null }
            .map { it.id }
            .distinct()
            .chunked(MAX_ISSUES)
            .fold(emptyMap()) { statuses, ids -> statuses + gitHub.issueStatuses(ids) }

    /** GitHub が畳んで見せるコメントは null にする */
    private fun ActivityNode.toEntry(
        ref: ItemRef,
        query: Query,
        statuses: Map<String, IssueStatus>,
    ): TimelineEntry<Post>? {
        if (comment == null) return toActivity(ref, query, statuses)?.let { TimelineEntry.Happened(it) }
        return comment.takeIf { !it.isMinimized }?.let { TimelineEntry.Said(it.toPost(EditableBody.Kind.Comment)) }
    }

    /** [ref] の PR か Issue に起きた出来事。見せないものは null にする */
    private fun ActivityNode.toActivity(
        ref: ItemRef,
        query: Query,
        statuses: Map<String, IssueStatus>,
    ): Activity? {
        val change = query.types[type]?.read(this) ?: return null
        val shown = items.mapNotNull { it.toItem(statuses) }.filterNot { it.ref.isSameAs(ref) }
        val names = listOfNotNull(id, ItemAnchor.nameIn(url), change.commit?.sha)
        return Activity(id, at ?: return null, author, listOf(change.copy(items = shown)), names.toSet())
    }

    /** [range] は、読む件数と、続きの位置の渡し方 */
    private class Query(
        item: String,
        types: List<ActivityType>,
        range: String,
        pageInfo: String = Nodes.PAGE_INFO,
        others: String = "",
    ) {
        val types = types.associateBy { it.name }

        val text =
            """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                item: $item(number: ${'$'}number) {
                  $others
                  timelineItems($range: ${'$'}after, itemTypes: [${types.joinToString { it.filter }}]) {
                    $pageInfo
                    nodes { __typename ${types.joinToString(" ") { it.selection }} }
                  }
                }
              }
            }
            """

        companion object {
            /** コメントの本文は大きく、多く読むほど待つ時間が延びるため、画面を埋めるのに足りる数だけを読む */
            private const val PAGE_SIZE = 30
            private const val COMMENTS = "comments { totalCount }"
            private val InIssue = ActivityType.Shared + ActivityType.IssueOnly + ActivityType.Comment

            val Pull = Query("pullRequest", ActivityType.Shared + ActivityType.PullOnly, "first: 100, after")
            val IssueFromFirst = Query("issue", InIssue, "first: $PAGE_SIZE, after", others = COMMENTS)
            val IssueFromLast =
                Query("issue", InIssue, "last: $PAGE_SIZE, before", Nodes.PAGE_INFO_FROM_LAST, others = COMMENTS)
        }
    }

    private companion object {
        /** 1 度に状態を読む Issue の数。GitHub は、これより多い ID を受け付けない */
        const val MAX_ISSUES = 100
    }
}

/** マージした PR には、マージと同時に閉じた出来事も付く */
internal fun List<ActivityNode>.withoutClosingByMerge(): List<ActivityNode> {
    if (none { it.type == "MergedEvent" }) return this
    val closing = lastOrNull { it.type == "ClosedEvent" }
    return filter { it !== closing }
}

data class ActivityList(
    /** 起きた順 */
    val activities: List<Activity>,
    /** 読めない出来事があったときの、GitHub の説明 */
    val error: String? = null,
)

/** [TimelineApi.page] で読んだ、コメントと出来事 */
class TimelinePage(
    val entries: Nodes<TimelineEntry<Post>>,
    /** GitHub が畳んで見せるコメントも含む、すべてのコメントの数 */
    val commentCount: Int,
    /** 読めない出来事があったときの、GitHub の説明 */
    val error: String?,
)

@Serializable
private class EventNode(
    @SerialName("node_id") val nodeId: String,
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
    val timelineItems: Nodes<
        @Serializable(CommentInNode::class)
        ActivityNode,
    >,
    val comments: CountNode? = null,
)
