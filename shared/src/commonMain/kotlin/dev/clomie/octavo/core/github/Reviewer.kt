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

    enum class State {
        Pending,

        /** 承認も変更の要求もせずに、コメントだけをした */
        Commented,
        Approved,
        ChangesRequested,
    }

    companion object {
        const val FIELDS =
            "reviewRequests(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { requestedReviewer { ${ActorNode.REVIEWER_FIELDS} } } } " +
                "latestOpinionatedReviews(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { state author { ${ActorNode.FIELDS} } } } " +
                "latestReviews(first: 100) " +
                "{ ${Nodes.PAGE_INFO} nodes { state author { ${ActorNode.FIELDS} } } }"

        /**
         * レビューを頼まれている人・結果を出した人・コメントだけをした人の順に並べる。100 人を超えた分は、画面に並べても読めないため捨てる。
         *
         * [opinionated] は承認と変更の要求だけ、[latest] はコメントも含む、人ごとの最後のレビューである。
         * 承認した後にコメントした人は、[latest] ではコメントになるため、[opinionated] の結果を優先する。
         * [author] は PR の作者である。会話に返事をしただけでもレビューになるため、並べない。
         */
        fun of(
            requests: Nodes<ReviewRequestNode>?,
            opinionated: Nodes<ReviewNode>?,
            latest: Nodes<ReviewNode>?,
            author: Actor,
        ): List<Reviewer> {
            val reviews = opinionated?.firstPage().orEmpty() + latest?.firstPage().orEmpty()
            val reviewed =
                reviews
                    .map { Reviewer(it.author?.toActor() ?: Actor.Ghost, stateOf(it)) }
                    .filter { it.actor.name != author.name }
                    // 取り消されたレビューより、後のコメントを見せる
                    .sortedBy { it.lastReview == State.Pending }
                    .distinctBy { it.actor.name }
                    .sortedBy { it.lastReview == State.Commented }
            val requested = requests?.firstPage().orEmpty().mapNotNull { it.requestedReviewer?.toActor() }
            val reviewers = requested.fold(reviewed) { all, actor -> all.request(actor) }
            return reviewers.sortedBy { !it.isRequested }
        }

        private fun stateOf(review: ReviewNode) =
            when (review.state) {
                "APPROVED" -> State.Approved
                "CHANGES_REQUESTED" -> State.ChangesRequested
                "COMMENTED" -> State.Commented
                else -> State.Pending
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
