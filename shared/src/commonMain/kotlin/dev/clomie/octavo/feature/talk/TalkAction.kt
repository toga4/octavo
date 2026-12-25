package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.core.reaction.ReactionKind

/** 会話の画面での操作 */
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

    /** コメント [subjectId] に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val subjectId: String,
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : TalkAction

    data class Send(
        val to: Recipient,
        val text: String,
    ) : TalkAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : TalkAction

    /** [TalkUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : TalkAction
}

/** 書いた文を送る先 */
sealed interface Recipient {
    /** PR 全体 */
    data object Pull : Recipient

    /** コードへのコメントの会話 [id] への返信 */
    data class Thread(
        val id: String,
    ) : Recipient
}
