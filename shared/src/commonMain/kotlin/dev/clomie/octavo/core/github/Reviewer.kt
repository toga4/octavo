package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** レビューを頼まれたか、レビューをした人 */
data class Reviewer(
    val actor: Actor,
    /** 最後のレビューの結果。取り消されたレビューは [State.Pending]、レビューをしていなければ null */
    val lastReview: State?,
    /** レビューを頼まれていて、まだ答えていない */
    val isRequested: Boolean = lastReview == null,
) {
    /** 頼み直した人は、前のレビューの結果ではなく、待っている状態として扱う */
    val state: State get() = lastReview?.takeUnless { isRequested } ?: State.Pending

    enum class State { Pending, Approved, ChangesRequested }

    companion object {
        const val FIELDS =
            "reviewRequests(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { requestedReviewer { ${ActorNode.REVIEWER_FIELDS} } } } " +
                "latestOpinionatedReviews(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { state author { ${ActorNode.FIELDS} } } }"

        /** レビューを頼まれている人を先に並べる。100 人を超えた分は、画面に並べても読めないため捨てる */
        fun of(
            requests: Nodes<ReviewRequestNode>?,
            latestReviews: Nodes<ReviewNode>?,
        ): List<Reviewer> {
            val reviewed =
                latestReviews?.firstPage().orEmpty().map { review ->
                    val state =
                        when (review.state) {
                            "APPROVED" -> State.Approved
                            "CHANGES_REQUESTED" -> State.ChangesRequested
                            else -> State.Pending
                        }
                    Reviewer(review.author?.toActor() ?: Actor.Ghost, state)
                }
            val requested = requests?.firstPage().orEmpty().mapNotNull { it.requestedReviewer?.toActor() }
            val reviewers = requested.fold(reviewed) { all, actor -> all.request(actor) }
            return reviewers.sortedBy { !it.isRequested }
        }
    }
}

/** [actor] にレビューを頼んだ一覧 */
fun List<Reviewer>.request(actor: Actor): List<Reviewer> =
    if (any { it.actor.name == actor.name }) {
        map { if (it.actor.name == actor.name) it.copy(isRequested = true) else it }
    } else {
        this + Reviewer(actor, lastReview = null)
    }

/** [actor] への依頼を取り消した一覧。前にレビューをした人は、その結果に戻す */
fun List<Reviewer>.cancel(actor: Actor): List<Reviewer> =
    mapNotNull {
        when {
            it.actor.name != actor.name -> it
            it.lastReview == null -> null
            else -> it.copy(isRequested = false)
        }
    }

@Serializable
class ReviewRequestNode(
    val requestedReviewer: ActorNode? = null,
)

@Serializable
class ReviewNode(
    val state: String,
    val author: ActorNode? = null,
)
