package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.attribute.AttributeAction
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.item.ItemControlAction
import dev.clomie.octavo.core.project.ItemProjectsAction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.relation.RelatedIssue

/** 概要の画面での操作 */
sealed interface PullAction {
    /** 会話の変更が終わった。マージできるかなどが変わるため、読んでいる途中でも読み直す */
    data object TalksChanged : PullAction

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

    /** レビュアーを変える */
    sealed interface Review : PullAction

    /** 名前が [word] に合う、レビュアーの候補を探す */
    data class FindReviewers(
        val word: String,
    ) : Review

    /** [reviewer] にレビューを頼むか、頼んだことを取り消す */
    data class SetReviewer(
        val reviewer: Actor,
        val isRequested: Boolean,
    ) : Review

    /** 題名の下と「More」に並ぶ、PR の属性を変える */
    sealed interface ChangeProperty : PullAction

    /** 担当者やラベルなどを選ぶ */
    data class Attribute(
        val action: AttributeAction,
    ) : ChangeProperty

    /** 入っている Project と、その項目の値を変える */
    data class Project(
        val action: ItemProjectsAction,
    ) : ChangeProperty

    /** 購読とロックを変える */
    data class Control(
        val action: ItemControlAction,
    ) : ChangeProperty

    /** 題名か番号が [word] に合う、マージすると閉じる Issue の候補を探す */
    data class FindIssues(
        val word: String,
    ) : PullAction

    /** マージしたときに [issue] を閉じるか、やめる */
    data class SetClosingIssue(
        val issue: RelatedIssue,
        val isOn: Boolean,
    ) : PullAction
}

/** マージした変更の取り消し */
sealed interface RevertAction : PullAction {
    /** 変更を取り消す PR を作る。できると [PullUiState.revert] が決まる */
    data object Create : RevertAction

    /** [PullUiState.revert] の画面を開いた */
    data object Opened : RevertAction
}

/** マージのボタンと、その吹き出しでの操作 */
sealed interface MergeAction : PullAction {
    /** マージのボタンを押す。できれば確かめる表示に変え、できなければ理由を見せる */
    data object Press : MergeAction

    /** 鍵を開け閉めする。開けると、ルールを bypass してマージできる */
    data object ToggleLock : MergeAction

    /** 確かめる表示か、理由の吹き出しを閉じる */
    data object Leave : MergeAction

    /** マージの方法を選び直す */
    data class ChooseMethod(
        val method: MergeMethod,
    ) : MergeAction

    /** 条件がそろったらマージするように、予約するか、予約を取り消す */
    data class SetAutoMerge(
        val isOn: Boolean,
    ) : MergeAction

    /** 確かめた後に、マージする */
    data object Merge : MergeAction
}
