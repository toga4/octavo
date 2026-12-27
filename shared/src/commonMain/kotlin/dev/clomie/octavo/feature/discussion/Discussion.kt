package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.Post

data class Discussion(
    val id: String,
    val ref: DiscussionRef,
    val title: String,
    val body: Post,
    val category: DiscussionCategory,
    /** 閉じた理由。開いていれば null */
    val closedAs: CloseReason? = null,
    val labels: List<Label> = emptyList(),
    /** 答えに選ばれたコメントか返事。選ばれていなければ null */
    val answer: DiscussionComment? = null,
    val poll: Poll? = null,
    /** 返事を除いた、コメントの数 */
    val commentCount: Int = 0,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
)

data class DiscussionCategory(
    val name: String,
    /** 名前の前に付ける絵文字 */
    val emoji: String,
    /** コメントを、答えに選べる */
    val isAnswerable: Boolean,
)

enum class CloseReason(
    internal val code: String,
) {
    Resolved("RESOLVED"),
    Outdated("OUTDATED"),
    Duplicate("DUPLICATE"),
    ;

    companion object {
        /** 理由を付けられるようになる前に閉じたものは、解決したものとして見せる */
        fun of(code: String?): CloseReason = entries.find { it.code == code } ?: Resolved
    }
}

/** コメントか、コメントへの返事 */
data class DiscussionComment(
    val id: String,
    /** 返事だけが残っていて、文を見せられないときは null */
    val post: Post?,
    val isAnswer: Boolean = false,
    /** 書いた順。返事への返事は無い */
    val replies: List<DiscussionComment> = emptyList(),
)

/** 投票。1 人が 1 つを選び、選び直せない */
data class Poll(
    val question: String,
    val options: List<PollOption>,
    val canVote: Boolean,
) {
    val total: Int get() = options.sumOf { it.count }
}

data class PollOption(
    val id: String,
    val text: String,
    val count: Int,
    /** 自分が選んだ */
    val isMine: Boolean,
)
