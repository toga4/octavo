package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionKind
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

    /** 題名か番号が [word] に合う、元の Issue の候補を探す */
    data class FindOriginals(
        val word: String,
    ) : Find

    /** コメントと出来事の並び順を変える */
    data class Arrange(
        val order: ActivityOrder,
    ) : IssueAction

    /** コメントと出来事の一覧の、最後が画面に入った */
    data object ReadMore : IssueAction

    /** 本文かコメントの [post] の [index] 番目のチェックボックスを切り替える */
    data class ToggleTask(
        val post: Post,
        val index: Int,
    ) : IssueAction

    /** 本文かコメントの [subjectId] に、自分の [kind] を付けるか、外す */
    data class SetReaction(
        val subjectId: String,
        val kind: ReactionKind,
        val isOn: Boolean,
    ) : IssueAction

    /** コメントを付ける */
    data class Send(
        val text: String,
    ) : IssueAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : Find

    /** 名前が [word] に合う、担当者の候補を探す */
    data class FindAssignees(
        val word: String,
    ) : Find

    data class SetAssignee(
        val assignee: Assignee,
        val isOn: Boolean,
    ) : IssueAction

    /** ラベルの候補を読む */
    data object FindLabels : Find

    data class SetLabel(
        val label: Label,
        val isOn: Boolean,
    ) : IssueAction

    /** 題名と本文か、コメントを書き換える */
    data class Edit(
        val action: SourceAction,
    ) : IssueAction

    /** [IssueUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : IssueAction
}
