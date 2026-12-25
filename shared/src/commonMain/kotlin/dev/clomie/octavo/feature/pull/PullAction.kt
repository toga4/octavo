package dev.clomie.octavo.feature.pull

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
}
