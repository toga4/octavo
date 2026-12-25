package dev.clomie.octavo.feature.issue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class IssueViewModel(
    ref: IssueRef,
    private val api: IssueApi,
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(IssueUiState(ref))
    val state: StateFlow<IssueUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { issue -> mutableState.update { it.copy(issue = issue) } }

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.issue == null) { changes.reload() }

    fun perform(action: IssueAction) {
        val issue = state.value.issue ?: return
        when (action) {
            is IssueAction.SetStatus -> setStatus(issue, action.status)
            is IssueAction.ToggleTask -> toggleTask(action.post, action.index)
            is IssueAction.SetReaction -> setReaction(action.subjectId, action.kind, action.isOn)
            is IssueAction.Send -> send(issue, action.text)
            is IssueAction.FindPeople -> finder.find(action.word)
            IssueAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun setStatus(
        issue: Issue,
        status: IssueStatus,
    ) {
        if (status == issue.status) return
        tasks.change {
            api.setStatus(issue, status)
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
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
) {
    val error: String? get() = progress.error ?: issue?.error

    internal fun tasksOf(target: EditableBody): List<MarkdownTask>? =
        issue
            ?.let { it.comments + it.body }
            ?.find { it.editableBody == target }
            ?.body
            ?.tasks()
}
