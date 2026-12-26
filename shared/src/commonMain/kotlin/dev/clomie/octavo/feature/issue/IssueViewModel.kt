package dev.clomie.octavo.feature.issue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.label.set
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.countChange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class IssueViewModel(
    ref: IssueRef,
    private val api: IssueApi,
    private val assigneeApi: AssigneeApi,
    private val labelApi: LabelApi,
    originalApi: OriginalApi,
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(IssueUiState(ref))
    val state: StateFlow<IssueUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.show(progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { issue -> mutableState.update { it.copy(issue = issue) } }

    private val sources =
        SourceEditing(
            api.sources,
            tasks,
            reload = changes::reload,
            onOpen = { opened -> mutableState.update { it.copy(opened = opened) } },
            onSave = { body -> mutableState.update { it.copy(sentTo = body) } },
        )

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    private val assigneeFinder =
        ChoiceFinder(viewModelScope, search = { word -> assigneeApi.candidates(ref, word) }) { choices ->
            mutableState.update { it.copy(assigneeChoices = choices) }
        }

    private val labelFinder =
        ChoiceFinder(viewModelScope, search = { labelApi.all(ref.repository) }) { choices ->
            mutableState.update { it.copy(labelChoices = choices) }
        }

    private val originalFinder =
        ChoiceFinder(viewModelScope, search = { word -> originalApi.candidates(ref, word) }) { choices ->
            mutableState.update { it.copy(originalChoices = choices) }
        }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.issue == null) { changes.reload() }

    fun perform(action: IssueAction) {
        val issue = state.value.issue ?: return
        when (action) {
            is IssueAction.SetStatus -> setStatus(issue, action.status, action.original)
            is IssueAction.FindOriginals -> originalFinder.find(action.word)
            is IssueAction.ToggleTask -> toggleTask(action.post, action.index)
            is IssueAction.SetReaction -> setReaction(action.subjectId, action.kind, action.isOn)
            is IssueAction.Send -> send(issue, action.text)
            is IssueAction.FindPeople -> finder.find(action.word)
            is IssueAction.FindAssignees -> assigneeFinder.find(action.word)
            is IssueAction.SetAssignee -> setAssignee(issue, action.assignee, action.isOn)
            IssueAction.FindLabels -> labelFinder.find(word = "")
            is IssueAction.SetLabel -> setLabel(issue, action.label, action.isOn)
            is IssueAction.Edit -> sources.perform(action.action)
            IssueAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun setStatus(
        issue: Issue,
        status: IssueStatus,
        original: RelatedIssue?,
    ) {
        // GitHub は、Duplicate にした後で、元の Issue だけを変えることを受け付けない
        if (status == issue.status) return
        tasks.change {
            api.setStatus(issue, status, original)
            changes.reload()
        }
    }

    private fun toggleTask(
        post: Post,
        index: Int,
    ) {
        val target = post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[post] は前に押す前の内容のままになる
        val shown = state.value.tasksOf(target) ?: return
        changes.perform(
            { issue ->
                issue.changePosts {
                    if (it.editableBody == target) it.copy(body = it.body.toggleTask(shown, index)) else it
                }
            },
        ) { api.toggleTask(target, shown, index) }
    }

    private fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = changes.perform(
        { issue ->
            issue.changePosts {
                if (it.reactions.subjectId == subjectId) it.copy(reactions = it.reactions.set(kind, isOn)) else it
            }
        },
    ) { api.setReaction(subjectId, kind, isOn) }

    /** GitHub は、人数の上限を超えた担当者を無視するため、送った後に読み直す */
    private fun setAssignee(
        issue: Issue,
        assignee: Assignee,
        isOn: Boolean,
    ) = changes.perform(
        { shown ->
            val others = shown.assignees.filterNot { it.id == assignee.id }
            shown.copy(assignees = others + listOfNotNull(assignee.takeIf { isOn }))
        },
        reloadsAfter = true,
    ) { assigneeApi.set(issue, assignee, isOn) }

    private fun setLabel(
        issue: Issue,
        label: Label,
        isOn: Boolean,
    ) = changes.perform({ it.copy(labels = it.labels.set(label, isOn)) }) { labelApi.set(issue.id, label, isOn) }

    private fun send(
        issue: Issue,
        text: String,
    ) {
        val body = text.trim()
        if (body.isEmpty()) return
        tasks.change {
            api.send(issue, body)
            // 読み直せなくても、送った文をもう一度送らせない
            mutableState.update { it.copy(sentTo = Recipient.Whole) }
            changes.reload()
        }
    }
}

data class IssueUiState(
    val ref: IssueRef,
    val issue: Issue? = null,
    val progress: Progress = Progress(),
    /** 書き換えるために読んだ文。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val assigneeChoices: Choices<Assignee> = Choices(),
    val labelChoices: Choices<Label> = Choices(),
    /** Duplicate にするときに選ぶ、元の Issue の候補 */
    val originalChoices: Choices<RelatedIssue> = Choices(),
    /** 送り終えた変更の数。増えたらタイムラインを読み直す */
    val changeCount: Int = 0,
) {
    val error: String? get() = progress.error ?: issue?.error

    internal fun show(progress: Progress) =
        copy(progress = progress, changeCount = changeCount.countChange(this.progress, progress))

    internal fun tasksOf(target: EditableBody): List<MarkdownTask>? =
        issue
            ?.let { it.comments + it.body }
            ?.find { it.editableBody == target }
            ?.body
            ?.tasks()
}
