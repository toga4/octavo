package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.settings.ActivityOrder

/** Discussion の画面での操作 */
sealed interface DiscussionAction {
    /** 本文かコメントの [post] の [index] 番目のチェックボックスを切り替える */
    data class ToggleTask(
        val post: Post,
        val index: Int,
    ) : DiscussionAction

    /** 本文かコメントの [subjectId] に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val subjectId: String,
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : DiscussionAction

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
