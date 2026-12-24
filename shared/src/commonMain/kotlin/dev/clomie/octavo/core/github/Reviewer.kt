package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** レビューを頼まれたか、レビューをした人 */
data class Reviewer(
    val actor: Actor,
    val state: State,
) {
    enum class State { Pending, Approved, ChangesRequested }

    companion object {
        const val FIELDS =
            "reviewRequests(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { requestedReviewer { ${ActorNode.REVIEWER_FIELDS} } } } " +
                "latestOpinionatedReviews(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { state author { ${ActorNode.FIELDS} } } }"

        /**
         * レビューを頼み直した人は、前のレビューの結果ではなく、待っている状態として扱う。
         *
         * 100 人を超えた分は、画面に並べても読めないため捨てる。
         */
        fun of(
            requests: Nodes<ReviewRequestNode>?,
            latestReviews: Nodes<ReviewNode>?,
        ): List<Reviewer> {
            val pending =
                requests
                    ?.firstPage()
                    .orEmpty()
                    .mapNotNull { it.requestedReviewer }
                    .map { Reviewer(it.toActor(), State.Pending) }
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
            return (pending + reviewed).distinctBy { it.actor.name }
        }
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
