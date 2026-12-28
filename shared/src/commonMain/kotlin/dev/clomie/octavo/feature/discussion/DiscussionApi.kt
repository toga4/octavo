package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.discussion.CategoryNode
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.settings.ActivityOrder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Instant

class DiscussionApi(
    private val gitHub: GitHubClient,
) {
    val sources = SourceApi(gitHub)

    suspend fun load(ref: DiscussionRef): Discussion {
        val response = gitHub.graphql<DiscussionData<DiscussionNode>>(DISCUSSION_QUERY) { put(ref) }
        return response.readable.repository.discussion
            .toDiscussion(ref, response.error)
            .also { gitHub.titles.remember(ref.url, it.title) }
    }

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: DiscussionRef): String? = gitHub.titles[ref.url]

    /** コメントを [order] の順に、[after] の続きから 1 ページ読む。返事は、すべて読む */
    suspend fun comments(
        ref: DiscussionRef,
        order: ActivityOrder,
        after: String?,
    ): Nodes<DiscussionComment> {
        val isNewestFirst = order == ActivityOrder.NewestFirst
        val query = if (isNewestFirst) NEWEST_COMMENTS_QUERY else OLDEST_COMMENTS_QUERY
        val page =
            gitHub
                .graphql<DiscussionData<CommentsNode>>(query) {
                    put(ref)
                    put("after", after)
                }.complete()
                .repository.discussion.comments
        val replies = page.firstPage().associate { it.id to repliesOf(it) }
        val comments = page.mapNotNull { it.toComment(replies[it.id].orEmpty()) }
        return if (isNewestFirst) comments.reversed() else comments
    }

    /** [replyTo] のコメントへの返事か、null なら新しいコメントを書く */
    suspend fun send(
        discussion: Discussion,
        replyTo: String?,
        text: String,
    ) = gitHub.mutate("addDiscussionComment") {
        put("discussionId", discussion.id)
        if (replyTo != null) put("replyToId", replyTo)
        put("body", text)
    }

    private suspend fun repliesOf(comment: CommentNode): List<DiscussionComment> =
        comment.replies
            ?.all { after ->
                gitHub
                    .graphql<RepliesData>(REPLIES_QUERY) {
                        put("id", comment.id)
                        put("after", after)
                    }.complete()
                    .node.replies
            }.orEmpty()
            .mapNotNull { it.toComment(replies = emptyList()) }

    private fun JsonObjectBuilder.put(ref: DiscussionRef) {
        put("owner", ref.owner)
        put("repo", ref.repo)
        put("number", ref.number)
    }

    private companion object {
        const val REPLIES = "${Nodes.PAGE_INFO} nodes { ${CommentNode.FIELDS} }"
        const val COMMENT = "${CommentNode.FIELDS} replies(first: 100) { $REPLIES }"

        const val DISCUSSION_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                discussion(number: ${'$'}number) {
                  id title bodyHTML createdAt closed stateReason viewerCanUpdate viewerDidAuthor
                  viewerCanLabel viewerCanClose viewerCanReopen viewerCanDelete
                  upvoteCount viewerHasUpvoted viewerCanUpvote
                  ${ReactionGroupNode.FIELDS}
                  author { ${ActorNode.FIELDS} }
                  category { ${CategoryNode.FIELDS} }
                  ${LabelNode.FIELDS}
                  answer { ${CommentNode.FIELDS} }
                  poll {
                    question viewerCanVote
                    options(first: 100) { ${Nodes.PAGE_INFO} nodes { id option totalVoteCount viewerHasVoted } }
                  }
                  comments { totalCount }
                }
              }
            }
        """

        const val OLDEST_COMMENTS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                discussion(number: ${'$'}number) {
                  comments(first: 30, after: ${'$'}after) { ${Nodes.PAGE_INFO} nodes { $COMMENT } }
                }
              }
            }
        """

        const val NEWEST_COMMENTS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                discussion(number: ${'$'}number) {
                  comments(last: 30, before: ${'$'}after) { ${Nodes.PAGE_INFO_FROM_LAST} nodes { $COMMENT } }
                }
              }
            }
        """

        const val REPLIES_QUERY = """
            query(${'$'}id: ID!, ${'$'}after: String) {
              node(id: ${'$'}id) {
                ... on DiscussionComment { replies(first: 100, after: ${'$'}after) { $REPLIES } }
              }
            }
        """
    }
}

@Serializable
private class DiscussionData<T>(
    val repository: RepositoryNode<T>,
)

@Serializable
private class RepositoryNode<T>(
    val discussion: T,
)

@Serializable
private class CommentsNode(
    val comments: Nodes<CommentNode>,
)

@Serializable
private class RepliesData(
    val node: RepliesNode,
)

@Serializable
private class RepliesNode(
    val replies: Nodes<CommentNode>,
)

@Serializable
private class Count(
    val totalCount: Int,
)

@Serializable
private class DiscussionNode(
    private val id: String,
    private val title: String,
    private val bodyHTML: String,
    private val createdAt: Instant,
    private val closed: Boolean,
    private val stateReason: String? = null,
    private val viewerCanUpdate: Boolean,
    private val viewerDidAuthor: Boolean,
    private val viewerCanLabel: Boolean,
    private val viewerCanClose: Boolean,
    private val viewerCanReopen: Boolean,
    private val viewerCanDelete: Boolean,
    private val upvoteCount: Int,
    private val viewerHasUpvoted: Boolean,
    private val viewerCanUpvote: Boolean,
    private val viewerCanReact: Boolean,
    private val reactionGroups: List<ReactionGroupNode>? = null,
    private val author: ActorNode? = null,
    private val category: CategoryNode,
    private val labels: Nodes<LabelNode>? = null,
    private val answer: CommentNode? = null,
    private val poll: PollNode? = null,
    private val comments: Count,
) {
    fun toDiscussion(
        ref: DiscussionRef,
        error: String?,
    ) = Discussion(
        id = id,
        ref = ref,
        title = title,
        body =
            Post(
                author = author?.toActor() ?: Actor.Ghost,
                createdAt = createdAt,
                body = readMarkdown(bodyHTML),
                reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
                editableBody = if (viewerCanUpdate) EditableBody(EditableBody.Kind.Discussion, id) else null,
                isMine = viewerDidAuthor,
            ),
        category = category.toCategory(),
        closedAs = if (closed) CloseReason.of(stateReason) else null,
        labels = LabelNode.toLabels(labels),
        answer = answer?.toComment(replies = emptyList()),
        poll = poll?.toPoll(),
        upvotes = Upvotes(upvoteCount, viewerHasUpvoted, viewerCanUpvote),
        permissions =
            DiscussionPermissions(
                canSetCategory = viewerCanUpdate,
                canSetLabels = viewerCanLabel,
                canClose = viewerCanClose,
                canReopen = viewerCanReopen,
                canDelete = viewerCanDelete,
            ),
        commentCount = comments.totalCount,
        error = error,
    )
}

@Serializable
private class PollNode(
    private val question: String,
    private val viewerCanVote: Boolean,
    private val options: Nodes<PollOptionNode>,
) {
    // 選択肢は 8 つまでしか作れない
    fun toPoll() = Poll(question, options.firstPage().map { it.toOption() }, viewerCanVote)
}

@Serializable
private class PollOptionNode(
    private val id: String,
    private val option: String,
    private val totalVoteCount: Int,
    private val viewerHasVoted: Boolean,
) {
    fun toOption() = PollOption(id, option, totalVoteCount, viewerHasVoted)
}

@Serializable
private class CommentNode(
    val id: String,
    private val author: ActorNode? = null,
    private val createdAt: Instant,
    private val bodyHTML: String,
    private val deletedAt: Instant? = null,
    /** GitHub が畳んで見せるコメント */
    private val isMinimized: Boolean,
    private val isAnswer: Boolean,
    private val viewerCanMarkAsAnswer: Boolean,
    private val viewerCanUnmarkAsAnswer: Boolean,
    private val viewerCanDelete: Boolean,
    private val upvoteCount: Int,
    private val viewerHasUpvoted: Boolean,
    private val viewerCanUpvote: Boolean,
    private val viewerCanUpdate: Boolean,
    private val viewerDidAuthor: Boolean,
    private val viewerCanReact: Boolean,
    private val reactionGroups: List<ReactionGroupNode>? = null,
    private val url: String = "",
    /** コメントだけが持つ */
    val replies: Nodes<CommentNode>? = null,
) {
    /** 消したか畳んだコメントは、返事があるときだけ残す */
    fun toComment(replies: List<DiscussionComment>): DiscussionComment? {
        val isGone = deletedAt != null || isMinimized
        if (isGone && replies.isEmpty()) return null
        return DiscussionComment(
            id,
            if (isGone) null else toPost(),
            isAnswer,
            canSetAnswer = if (isAnswer) viewerCanUnmarkAsAnswer else viewerCanMarkAsAnswer,
            Upvotes(upvoteCount, viewerHasUpvoted, viewerCanUpvote),
            replies,
        )
    }

    private fun toPost() =
        Post(
            author = author?.toActor() ?: Actor.Ghost,
            createdAt = createdAt,
            body = readMarkdown(bodyHTML),
            reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
            editableBody = if (viewerCanUpdate) EditableBody(EditableBody.Kind.DiscussionComment, id) else null,
            deletable = if (viewerCanDelete) DeletableComment(DeletableComment.Kind.Discussion, id) else null,
            isMine = viewerDidAuthor,
            anchor = ItemAnchor.nameIn(url),
        )

    companion object {
        const val FIELDS =
            "id url author { ${ActorNode.FIELDS} } createdAt bodyHTML deletedAt isMinimized isAnswer " +
                "viewerCanMarkAsAnswer viewerCanUnmarkAsAnswer viewerCanDelete " +
                "upvoteCount viewerHasUpvoted viewerCanUpvote " +
                "viewerCanUpdate viewerDidAuthor ${ReactionGroupNode.FIELDS}"
    }
}
