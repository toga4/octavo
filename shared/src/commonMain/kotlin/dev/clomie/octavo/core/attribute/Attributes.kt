package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.pick.Choices

/** 題名の下に並べる、一覧から選ぶ属性 */
data class Attributes(
    val assignees: List<Assignee> = emptyList(),
    val canSetAssignees: Boolean = false,
    val labels: List<Label> = emptyList(),
    val canSetLabels: Boolean = false,
    val milestone: Milestone? = null,
    val canSetMilestone: Boolean = false,
    /** PR には無い */
    val type: IssueType? = null,
    val canSetType: Boolean = false,
) {
    companion object {
        /** PR と Issue のどちらからも読む項目 */
        const val FIELDS =
            "viewerCanAssign viewerCanLabel " +
                "assignedActors(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.PERSON_FIELDS} } } " +
                "${LabelNode.FIELDS} milestone { ${MilestoneNode.FIELDS} }"

        /** Issue だけから読む項目 */
        const val ISSUE_FIELDS = "viewerCanSetMilestone viewerCanType issueType { ${IssueTypeNode.FIELDS} }"
    }
}

/** [Attributes] を選ぶ一覧の候補 */
data class AttributeChoices(
    val assignees: Choices<Assignee> = Choices(),
    val labels: Choices<Label> = Choices(),
    val milestones: Choices<Milestone> = Choices(),
    val types: Choices<IssueType> = Choices(),
)

/** 属性を選ぶ操作 */
sealed interface AttributeAction {
    /** 名前が [word] に合う、担当者の候補を探す */
    data class FindAssignees(
        val word: String,
    ) : AttributeAction

    data class SetAssignee(
        val assignee: Assignee,
        val isOn: Boolean,
    ) : AttributeAction

    data object FindLabels : AttributeAction

    data class SetLabel(
        val label: Label,
        val isOn: Boolean,
    ) : AttributeAction

    data object FindMilestones : AttributeAction

    /** null なら外す */
    data class SetMilestone(
        val milestone: Milestone?,
    ) : AttributeAction

    data object FindTypes : AttributeAction

    /** null なら外す */
    data class SetType(
        val type: IssueType?,
    ) : AttributeAction
}
