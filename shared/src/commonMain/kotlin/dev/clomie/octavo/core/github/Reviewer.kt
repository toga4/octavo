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
            "reviewRequests(first: 20) { nodes { requestedReviewer { ${ActorNode.REVIEWER_FIELDS} } } } " +
                "latestOpinionatedReviews(first: 20) { nodes { state author { ${ActorNode.FIELDS} } } }"

        /** レビューを頼み直した人は、前のレビューの結果ではなく、待っている状態として扱う */
        fun of(
            requests: Nodes<ReviewRequestNode>,
            latestReviews: Nodes<ReviewNode>,
        ): List<Reviewer> {
            val pending =
                requests.values.mapNotNull { it.requestedReviewer }.map { Reviewer(it.toActor(), State.Pending) }
            val reviewed =
                latestReviews.values.map { review ->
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
