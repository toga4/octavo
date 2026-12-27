package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.mention.PeopleApi
import kotlinx.serialization.json.put

/** Discussion の画面が使う API */
class DiscussionApis(
    val discussion: DiscussionApi,
    val changes: DiscussionChangeApi,
    val categories: CategoryApi,
    val labels: LabelApi,
    val people: PeopleApi,
) {
    constructor(gitHub: GitHubClient) :
        this(
            DiscussionApi(gitHub),
            DiscussionChangeApi(gitHub),
            CategoryApi(gitHub),
            LabelApi(gitHub),
            PeopleApi(gitHub),
        )
}

/** Discussion とコメントを変える。どの操作も、ID で相手を指す */
class DiscussionChangeApi(
    private val gitHub: GitHubClient,
) {
    /** Discussion かコメント [subjectId] に、自分の賛成を付けるか、外す */
    suspend fun setUpvoted(
        subjectId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addUpvote" else "removeUpvote") { put("subjectId", subjectId) }

    /** 投票する。GitHub の API には、投票を取り消す mutation が無い */
    suspend fun vote(optionId: String) = gitHub.mutate("addDiscussionPollVote") { put("pollOptionId", optionId) }

    /** コメント [commentId] を答えに選ぶか、外す。答えは、Discussion に 1 つだけである */
    suspend fun setAnswer(
        commentId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "markDiscussionCommentAsAnswer" else "unmarkDiscussionCommentAsAnswer") {
        put("id", commentId)
    }

    suspend fun close(
        discussionId: String,
        reason: CloseReason,
    ) = gitHub.mutate("closeDiscussion") {
        put("discussionId", discussionId)
        put("reason", reason.code)
    }

    suspend fun reopen(discussionId: String) = gitHub.mutate("reopenDiscussion") { put("discussionId", discussionId) }

    suspend fun setCategory(
        discussionId: String,
        category: DiscussionCategory,
    ) = gitHub.mutate("updateDiscussion") {
        put("discussionId", discussionId)
        put("categoryId", category.id)
    }

    suspend fun deleteComment(commentId: String) = gitHub.mutate("deleteDiscussionComment") { put("id", commentId) }

    suspend fun delete(discussionId: String) = gitHub.mutate("deleteDiscussion") { put("id", discussionId) }
}
