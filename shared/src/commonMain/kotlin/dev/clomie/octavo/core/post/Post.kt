package dev.clomie.octavo.core.post

import dev.clomie.octavo.core.diff.Patch
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownHtml
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.Reactions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 1 人が書いた文。PR や Issue のコメントと、レビューに添えた文 */
data class Post(
    val author: Actor,
    val createdAt: Instant,
    val body: List<MarkdownBlock>,
    val reactions: Reactions,
    /** 本文を変えられないときは null */
    val editableBody: EditableBody? = null,
    /** 消せないときは null */
    val deletable: DeletableComment? = null,
    /** 自分が書いた文 */
    val isMine: Boolean = false,
    /** 送っていないレビューに入っていて、自分にだけ見えるコメント */
    val isPending: Boolean = false,
    /** レビューに添えた文なら、そのレビューの結果。承認と変更の要求だけを区別する */
    val verdict: Reviewer.State? = null,
    /** この文を指すリンクの [ItemAnchor.name]。リンクが指さない文なら null */
    val anchor: String? = null,
    /** コードへのコメントなら、それを含むレビューを指すリンクの [ItemAnchor.name] */
    val review: String? = null,
) {
    val id: String get() = reactions.subjectId
}

/** PR か Issue [subjectId] の全体に、コメントを付ける */
suspend fun GitHubClient.addComment(
    subjectId: String,
    text: String,
) = mutate("addComment") {
    put("subjectId", subjectId)
    put("body", text)
}

/** GraphQL のコメント。PR や Issue 全体へのコメント・レビューに添えた文・コードへのコメントを受け取る */
@Serializable
class PostNode(
    val id: String,
    private val author: ActorNode? = null,
    private val createdAt: Instant,
    @SerialName("bodyHTML") val body: MarkdownHtml,
    /** GitHub が畳んで見せるコメント */
    val isMinimized: Boolean,
    private val viewerCanUpdate: Boolean,
    private val viewerCanDelete: Boolean,
    private val viewerDidAuthor: Boolean,
    private val viewerCanReact: Boolean,
    private val reactionGroups: List<ReactionGroupNode>? = null,
    /** レビューと、コードへのコメントだけが持つ */
    private val state: String? = null,
    /** コードへのコメントだけが持つ */
    val diffHunk: Patch? = null,
    private val url: String = "",
    /** コードへのコメントだけが持つ */
    private val pullRequestReview: ReviewNode? = null,
) {
    fun toPost(kind: EditableBody.Kind) =
        Post(
            author = author?.toActor() ?: Actor.Ghost,
            createdAt = createdAt,
            body = body,
            reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
            editableBody = if (viewerCanUpdate) EditableBody(kind, id) else null,
            deletable = if (viewerCanDelete) kind.toDeletable(id) else null,
            isMine = viewerDidAuthor,
            isPending = state == "PENDING",
            verdict =
                when (state) {
                    "APPROVED" -> Reviewer.State.Approved
                    "CHANGES_REQUESTED" -> Reviewer.State.ChangesRequested
                    else -> null
                },
            anchor = ItemAnchor.nameIn(url),
            review = pullRequestReview?.let { ItemAnchor.nameIn(it.url) },
        )

    @Serializable
    class ReviewNode(
        val url: String,
    )

    companion object {
        const val FIELDS =
            "id url author { ${ActorNode.FIELDS} } createdAt bodyHTML isMinimized viewerCanUpdate viewerCanDelete " +
                "viewerDidAuthor ${ReactionGroupNode.FIELDS}"
        const val FIELDS_IN_REVIEW = "$FIELDS state"
        const val FIELDS_IN_THREAD = "$FIELDS_IN_REVIEW diffHunk pullRequestReview { url }"
    }
}

/** レビューに添えた文は、レビューと一緒にしか消せないため、消せるコメントに含めない */
private fun EditableBody.Kind.toDeletable(id: String): DeletableComment? =
    when (this) {
        EditableBody.Kind.Comment -> DeletableComment(DeletableComment.Kind.Whole, id)
        EditableBody.Kind.ReviewComment -> DeletableComment(DeletableComment.Kind.Review, id)
        else -> null
    }
