package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.label.set
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import kotlinx.coroutines.CoroutineScope

/** 属性の候補を読み、選んだものを送る */
class AttributeApis(
    val assignees: AssigneeApi,
    val labels: LabelApi,
    val milestones: MilestoneApi,
    val types: IssueTypeApi,
) {
    constructor(gitHub: GitHubClient) :
        this(AssigneeApi(gitHub), LabelApi(gitHub), MilestoneApi(gitHub), IssueTypeApi(gitHub))
}

/** 画面が見せている PR か Issue の属性を、選んだものに変える */
class AttributeEditor<T : Any>(
    private val ref: TrackedRef,
    private val apis: AttributeApis,
    private val scope: CoroutineScope,
    private val changes: InstantChanges<T>,
    /** 候補を見つけたときに、画面の状態を変える */
    private val onFind: ((AttributeChoices) -> AttributeChoices) -> Unit,
    /** PR か Issue の属性を変えたものを返す */
    private val edit: (T, (Attributes) -> Attributes) -> T,
    /** 送り終えたとき */
    private val onSent: () -> Unit = {},
) {
    private val assignees =
        finder({ word -> apis.assignees.candidates(ref, word) }) { all, found -> all.copy(assignees = found) }
    private val labels = finder({ apis.labels.all(ref.repository) }) { all, found -> all.copy(labels = found) }
    private val milestones =
        finder({ apis.milestones.open(ref.repository) }) { all, found -> all.copy(milestones = found) }
    private val types = finder({ apis.types.all(ref.repository) }) { all, found -> all.copy(types = found) }

    private fun <C : Choice> finder(
        search: suspend (word: String) -> List<C>,
        show: (AttributeChoices, Choices<C>) -> AttributeChoices,
    ) = ChoiceFinder(scope, search) { found -> onFind { show(it, found) } }

    /** [itemId] は、PR か Issue の ID である */
    fun perform(
        itemId: String,
        action: AttributeAction,
    ) = when (action) {
        is AttributeAction.FindAssignees -> {
            assignees.find(action.word)
        }

        AttributeAction.FindLabels -> {
            labels.find(word = "")
        }

        AttributeAction.FindMilestones -> {
            milestones.find(word = "")
        }

        AttributeAction.FindTypes -> {
            types.find(word = "")
        }

        is AttributeAction.SetAssignee -> {
            setAssignee(itemId, action)
        }

        is AttributeAction.SetLabel -> {
            change({ it.copy(labels = it.labels.set(action.label, action.isOn)) }) {
                apis.labels.set(itemId, action.label, action.isOn)
            }
        }

        is AttributeAction.SetMilestone -> {
            change({ it.copy(milestone = action.milestone) }) { apis.milestones.set(ref, itemId, action.milestone) }
        }

        is AttributeAction.SetType -> {
            change({ it.copy(type = action.type) }) { apis.types.set(itemId, action.type) }
        }
    }

    /** GitHub は、人数の上限を超えた担当者を無視するため、送った後に読み直す */
    private fun setAssignee(
        itemId: String,
        action: AttributeAction.SetAssignee,
    ) = change(
        { shown ->
            val others = shown.assignees.filterNot { it.id == action.assignee.id }
            shown.copy(assignees = others + listOfNotNull(action.assignee.takeIf { action.isOn }))
        },
        reloadsAfter = true,
    ) { apis.assignees.set(itemId, action.assignee, action.isOn) }

    private fun change(
        change: (Attributes) -> Attributes,
        reloadsAfter: Boolean = false,
        send: suspend () -> Unit,
    ) = changes.perform({ edit(it, change) }, reloadsAfter) {
        send()
        onSent()
    }
}
