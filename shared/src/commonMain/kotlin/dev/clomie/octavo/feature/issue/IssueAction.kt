package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.attribute.AttributeAction
import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControlAction
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.project.ItemProjectsAction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.settings.ActivityOrder

/** Issue の画面での操作 */
sealed interface IssueAction {
    data class SetStatus(
        val status: IssueStatus,
        /** Duplicate にするときに選んだ、元の Issue */
        val original: RelatedIssue? = null,
    ) : IssueAction

    /** 選ぶ値の候補を探す */
    sealed interface Find : IssueAction

    /** 題名か番号が [word] に合う、つなぐ Issue の候補を探す */
    data class FindIssues(
        val word: String,
    ) : Find

    /** 題名か番号が [word] に合う、つなぐ PR の候補を探す */
    data class FindPulls(
        val word: String,
    ) : Find

    /** Issue を移せるリポジトリを探す */
    data object FindTargets : Find

    /** コメントと出来事の読み方を変える */
    sealed interface Read : IssueAction

    /** コメントと出来事の並び順を変える */
    data class Arrange(
        val order: ActivityOrder,
    ) : Read

    /** コメントと出来事の一覧の、最後が画面に入った */
    data object ReadMore : Read

    /** 本文かコメントを、書き直さずに変えるか、コメントを消す */
    sealed interface ChangePost : IssueAction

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

    data class DeleteComment(
        val comment: DeletableComment,
    ) : ChangePost

    /** コメントを付ける */
    data class Send(
        val text: String,
    ) : IssueAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : Find

    /** 題名の下と「More」に並ぶ、Issue の属性を変える */
    sealed interface ChangeProperty : IssueAction

    /** 担当者やラベルなどを選ぶ */
    data class Attribute(
        val action: AttributeAction,
    ) : ChangeProperty

    /** 項目 [field] の値を [value] にする。null なら外す */
    data class SetField(
        val field: Field,
        val value: FieldValue?,
    ) : ChangeProperty

    /** 入っている Project と、その項目の値を変える */
    data class Project(
        val action: ItemProjectsAction,
    ) : ChangeProperty

    /** 購読・ロック・固定を変える */
    data class Control(
        val action: ItemControlAction,
    ) : ChangeProperty

    /** ほかの Issue か PR との関係を変える */
    sealed interface Relate : IssueAction

    /** null なら外す */
    data class SetParent(
        val parent: RelatedIssue?,
    ) : Relate

    data class SetSubIssue(
        val issue: RelatedIssue,
        val isOn: Boolean,
    ) : Relate

    /** sub-issue の [issue] を、一覧の [to] の位置に動かす */
    data class MoveSubIssue(
        val issue: RelatedIssue,
        val to: Int,
    ) : Relate

    /** [issue] が閉じるまで進められないことにするか、やめる */
    data class SetBlockedBy(
        val issue: RelatedIssue,
        val isOn: Boolean,
    ) : Relate

    /** [issue] を、この Issue が閉じるまで進められないことにするか、やめる */
    data class SetBlocking(
        val issue: RelatedIssue,
        val isOn: Boolean,
    ) : Relate

    /** [pull] をマージしたときに、この Issue を閉じるか、やめる */
    data class SetPull(
        val pull: RelatedPull,
        val isOn: Boolean,
    ) : Relate

    /** Issue を、今の場所から無くす。終わると [IssueUiState.departure] が決まる */
    sealed interface Remove : IssueAction

    /** 別のリポジトリへ移す */
    data class Transfer(
        val target: TransferTarget,
    ) : Remove

    data object Delete : Remove

    /** 題名と本文か、コメントを書き換える */
    data class Edit(
        val action: SourceAction,
    ) : IssueAction

    /** [IssueUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : IssueAction
}
