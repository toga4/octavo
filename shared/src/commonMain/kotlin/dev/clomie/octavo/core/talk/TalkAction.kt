package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionKind

/** PR の会話の操作。題名と本文も、会話と同じ入力欄で書き換える */
sealed interface TalkAction {
    /** [post] の [index] 番目のチェックボックスを切り替える */
    data class ToggleTask(
        val post: Post,
        val index: Int,
    ) : TalkAction

    /** 会話 [id] を解決済みにするか、未解決に戻す */
    data class SetResolved(
        val id: String,
        val isResolved: Boolean,
    ) : TalkAction

    /** [talk] の [post] にある [suggestion] を、PR のブランチにコミットする */
    data class ApplySuggestion(
        val talk: Talk,
        val post: Post,
        val suggestion: MarkdownBlock.Suggestion,
    ) : TalkAction

    /** コメント [subjectId] に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val subjectId: String,
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : TalkAction

    data class Delete(
        val comment: DeletableComment,
    ) : TalkAction

    data class Send(
        val to: Recipient.NewPost,
        val text: String,
    ) : TalkAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : TalkAction

    /** 題名と本文か、コメントを書き換える */
    data class Edit(
        val action: SourceAction,
    ) : TalkAction

    /** [TalkUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : TalkAction
}
