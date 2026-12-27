package dev.clomie.octavo.core.github

import kotlinx.serialization.json.put

/** GitHub にある、消せるコメント */
data class DeletableComment(
    val kind: Kind,
    val id: String,
) {
    enum class Kind(
        internal val mutation: String,
    ) {
        /** PR か Issue の全体に付けたコメント */
        Whole("deleteIssueComment"),

        /** PR の行に付けたコメント */
        Review("deletePullRequestReviewComment"),
        Discussion("deleteDiscussionComment"),
    }
}

/** [comment] を消す。元には戻せない */
suspend fun GitHubClient.delete(comment: DeletableComment) = mutate(comment.kind.mutation) { put("id", comment.id) }
