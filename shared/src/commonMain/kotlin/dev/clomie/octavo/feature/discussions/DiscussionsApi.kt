package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.core.discussion.CategoryNode
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.discussion.DiscussionStatus
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.SearchTarget
import dev.clomie.octavo.core.github.searchPage
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.listing.ListedItem
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** 一覧の 1 件 */
data class DiscussionItem(
    override val id: String,
    override val ref: DiscussionRef,
    override val owner: Actor,
    override val title: String,
    val author: Actor,
    val category: DiscussionCategory,
    val status: DiscussionStatus,
    val upvotes: Int,
    /** 返事を除いた、コメントの数 */
    val comments: Int,
    val updatedAt: Instant,
    val labels: List<Label> = emptyList(),
) : ListedItem

class DiscussionsApi(
    private val gitHub: GitHubClient,
) {
    /** 検索の [query] に合う Discussion のうち、[after] の次のページ */
    suspend fun page(
        query: String,
        after: String?,
    ): FoundPage<DiscussionItem> =
        gitHub
            .searchPage<ItemNode>(query, FIELDS, after, SearchTarget.Discussions)
            .map(ItemNode::toItem)
            .also { gitHub.titles.remember(it.nodes.firstPage()) }

    private companion object {
        const val FIELDS = "... on Discussion { ${ItemNode.FIELDS} }"
    }
}

@Serializable
private class ItemNode(
    private val id: String,
    private val number: Int,
    private val title: String,
    private val closed: Boolean,
    private val stateReason: String? = null,
    /** 答えを選べないカテゴリでは null */
    private val isAnswered: Boolean? = null,
    private val upvoteCount: Int,
    private val updatedAt: Instant,
    private val repository: RepositoryNode,
    private val author: ActorNode? = null,
    private val category: CategoryNode,
    private val comments: CountNode,
    private val labels: Nodes<LabelNode>? = null,
) {
    fun toItem(): DiscussionItem {
        val owner = repository.owner.toActor()
        val category = category.toCategory()
        return DiscussionItem(
            id = id,
            ref = DiscussionRef(owner.name, repository.name, number),
            owner = owner,
            title = title,
            author = author?.toActor() ?: Actor.Ghost,
            category = category,
            status =
                DiscussionStatus(
                    closedAs = if (closed) CloseReason.of(stateReason) else null,
                    isAnswered = isAnswered == true,
                    isAnswerable = category.isAnswerable,
                ),
            upvotes = upvoteCount,
            comments = comments.totalCount,
            updatedAt = updatedAt,
            labels = LabelNode.toLabels(labels),
        )
    }

    companion object {
        const val FIELDS =
            "id number title closed stateReason isAnswered upvoteCount updatedAt ${RepositoryNode.FIELDS} " +
                "author { ${ActorNode.FIELDS} } category { ${CategoryNode.FIELDS} } " +
                "comments { totalCount } ${LabelNode.FIELDS}"
    }
}
