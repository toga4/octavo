package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.pick.Choice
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
    val upvotes: Upvotes = Upvotes(),
    val permissions: DiscussionPermissions = DiscussionPermissions(),
    /** 返事を除いた、コメントの数 */
    val commentCount: Int = 0,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
)

/** 自分に許されている、Discussion の全体の操作 */
data class DiscussionPermissions(
    val canSetCategory: Boolean = false,
    val canSetLabels: Boolean = false,
    val canClose: Boolean = false,
    val canReopen: Boolean = false,
    val canDelete: Boolean = false,
)

/** 賛成の数 */
data class Upvotes(
    val count: Int = 0,
    /** 自分も賛成している */
    val isMine: Boolean = false,
    val canVote: Boolean = false,
) {
    /** 自分の賛成を付けるか、外す */
    fun set(isOn: Boolean): Upvotes =
        if (isOn == isMine) this else copy(count = if (isOn) count + 1 else count - 1, isMine = isOn)
}

data class DiscussionCategory(
    val id: String,
    val name: String,
    /** 名前の前に付ける絵文字 */
    val emoji: String,
    /** コメントを、答えに選べる */
    val isAnswerable: Boolean,
) : Choice {
    override val key: String get() = id

    override fun matches(word: String): Boolean = name.contains(word, ignoreCase = true)
}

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
    /** 答えに選ぶか、答えに選ばれていれば外せる */
    val canSetAnswer: Boolean = false,
    val canDelete: Boolean = false,
    val upvotes: Upvotes = Upvotes(),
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

    /** 自分が [optionId] を選んだもの */
    fun vote(optionId: String): Poll =
        copy(
            options = options.map { if (it.id == optionId) it.copy(count = it.count + 1, isMine = true) else it },
            canVote = false,
        )
}

data class PollOption(
    val id: String,
    val text: String,
    val count: Int,
    /** 自分が選んだ */
    val isMine: Boolean,
)
