package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.settings.ActivityOrder

/** Discussion の画面での操作 */
sealed interface DiscussionAction {
    /** 本文かコメントを、書き直さずに変える */
    sealed interface ChangePost : DiscussionAction

    /** 本文かコメントの [post] の [index] 番目のチェックボックスを切り替える */
    data class ToggleTask(
        val post: Post,
        val index: Int,
    ) : ChangePost

    /** 本文かコメントの [subjectId] に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val subjectId: String,
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : ChangePost

    /** 賛成か投票をする */
    sealed interface Vote : DiscussionAction

    /** Discussion かコメント [subjectId] に、自分の賛成を付けるか、外す */
    data class SetUpvoted(
        val subjectId: String,
        val isOn: Boolean,
    ) : Vote

    data class VoteInPoll(
        val optionId: String,
    ) : Vote

    /** カテゴリ・ラベル・答えを選ぶ */
    sealed interface Choose : DiscussionAction

    data object FindCategories : Choose

    data class SetCategory(
        val category: DiscussionCategory,
    ) : Choose

    data object FindLabels : Choose

    data class SetLabel(
        val label: Label,
        val isOn: Boolean,
    ) : Choose

    /** [comment] を答えに選ぶか、外す */
    data class SetAnswer(
        val comment: DiscussionComment,
        val isOn: Boolean,
    ) : Choose

    /** 送り終えてから、GitHub の内容を読み直す操作 */
    sealed interface Manage : DiscussionAction

    /** [reason] で閉じる。null なら、もう一度開く */
    data class SetClosed(
        val reason: CloseReason?,
    ) : Manage

    data class DeleteComment(
        val comment: DeletableComment,
    ) : Manage

    /** Discussion を消す。終わると [DiscussionUiState.isGone] が true になる */
    data object Delete : Manage

    /** コメントの並び順を変える */
    data class Arrange(
        val order: ActivityOrder,
    ) : DiscussionAction

    /** コメントの一覧の、最後が画面に入った */
    data object ReadMore : DiscussionAction

    /** コメントか、コメントへの返事を書く */
    data class Send(
        val to: Recipient.NewPost,
        val text: String,
    ) : DiscussionAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : DiscussionAction

    /** 題名と本文か、コメントを書き換える */
    data class Edit(
        val action: SourceAction,
    ) : DiscussionAction

    /** [DiscussionUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : DiscussionAction
}
