package dev.clomie.octavo.feature.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.markdown.untoggleTask
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class TalkViewModel(
    private val ref: PullRequestRef,
    private val api: TalkApi,
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TalkUiState(ref))
    val state: StateFlow<TalkUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    /** [byUser] が false のときは、表示中の会話を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.talks == null) {
            reload()
        }

    fun perform(action: TalkAction) {
        when (action) {
            is TalkAction.ToggleTask -> toggleTask(action.post, action.index)
            is TalkAction.SetResolved -> setResolved(action.id, action.isResolved)
            is TalkAction.Send -> send(action.to, action.text)
            is TalkAction.FindPeople -> finder.find(action.word)
            TalkAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun toggleTask(
        post: Post,
        index: Int,
    ) {
        val target = post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[post] は前に押す前の内容のままになる
        val shown = state.value.bodyOf(target) ?: return
        changeAtOnce(
            show = { state -> state.changeBody(target) { it.toggleTask(index) } },
            hide = { state -> state.changeBody(target) { it.untoggleTask(index, before = shown) } },
        ) { api.toggleTask(target, shown, index) }
    }

    private fun setResolved(
        id: String,
        isResolved: Boolean,
    ) = changeAtOnce(
        show = { it.setResolved(id, isResolved) },
        hide = { it.setResolved(id, !isResolved) },
    ) { api.setResolved(id, isResolved) }

    /** 続けて押せるように、GitHub の応答を待たずに [show] で見せてから送る。変えられなければ [hide] で戻し、今の内容を読み直す */
    private fun changeAtOnce(
        show: (TalkUiState) -> TalkUiState,
        hide: (TalkUiState) -> TalkUiState,
        send: suspend () -> Unit,
    ) {
        mutableState.update(show)
        tasks.changeInOrder {
            try {
                send()
            } catch (e: GitHubException) {
                mutableState.update(hide)
                reload()
                throw e
            }
        }
    }

    private fun send(
        to: Recipient,
        text: String,
    ) {
        val body = text.trim()
        if (body.isEmpty()) return
        tasks.change {
            api.send(ref, to, body)
            // 読み直せなくても、送った文をもう一度送らせない
            mutableState.update { it.copy(sentTo = to) }
            reload()
        }
    }

    private suspend fun reload() {
        val talks = api.load(ref)
        mutableState.update { it.copy(talks = talks) }
    }
}

data class TalkUiState(
    val ref: PullRequestRef,
    val talks: List<Talk>? = null,
    val progress: Progress = Progress(),
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
) {
    val unresolved: List<Talk>? get() = talks?.filter { it.isUnresolved }

    internal fun setResolved(
        id: String,
        isResolved: Boolean,
    ) = copy(talks = talks?.map { if (it.id == id) it.copy(isResolved = isResolved) else it })

    internal fun bodyOf(target: EditableBody): List<MarkdownBlock>? =
        talks
            ?.flatMap { it.posts }
            ?.find { it.editableBody == target }
            ?.body

    internal fun changeBody(
        target: EditableBody,
        change: (List<MarkdownBlock>) -> List<MarkdownBlock>,
    ): TalkUiState {
        fun Post.changed() = if (editableBody == target) copy(body = change(body)) else this
        return copy(talks = talks?.map { talk -> talk.copy(posts = talk.posts.map { it.changed() }) })
    }
}
