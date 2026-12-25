package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionKind

/** 概要の画面での操作 */
sealed interface PullAction {
    data class ChangeState(
        val change: PullChange,
    ) : PullAction

    /** 本文の [index] 番目のチェックボックスを切り替える */
    data class ToggleTask(
        val index: Int,
    ) : PullAction

    /** 本文に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : PullAction

    /** 名前が [word] に合う、レビュアーの候補を探す */
    data class FindReviewers(
        val word: String,
    ) : PullAction

    /** [reviewer] にレビューを頼むか、頼んだことを取り消す */
    data class SetReviewer(
        val reviewer: Actor,
        val isRequested: Boolean,
    ) : PullAction

    /** ラベルの候補を読む */
    data object FindLabels : PullAction

    data class SetLabel(
        val label: Label,
        val isOn: Boolean,
    ) : PullAction

    /** 題名と本文を書き換える */
    data class Edit(
        val action: SourceAction,
    ) : PullAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : PullAction

    /** [PullUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : PullAction
}

/** マージのボタンと、その吹き出しでの操作 */
sealed interface MergeAction : PullAction {
    /** マージのボタンを押す。できれば確かめる表示に変え、できなければ理由を見せる */
    data object Press : MergeAction

    /** 鍵を開け閉めする。開けると、ルールを bypass してマージできる */
    data object ToggleLock : MergeAction

    /** 確かめる表示か、理由の吹き出しを閉じる */
    data object Leave : MergeAction

    /** 確かめた後に、マージする */
    data object Merge : MergeAction
}
