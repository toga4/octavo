package dev.clomie.octavo.feature.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.markdown.untoggleTask
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class TalkViewModel(
    private val ref: PullRequestRef,
    private val api: TalkApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TalkUiState(ref))
    val state: StateFlow<TalkUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false のときは、表示中の会話を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.talks == null) {
            reload()
        }

    /** [post] の [index] 番目のチェックボックスを切り替える。続けて押せるように、GitHub の応答を待たずに見せる */
    fun toggleTask(
        post: Post,
        index: Int,
    ) {
        val target = post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[post] は前に押す前の内容のままになる
        val shown = state.value.bodyOf(target) ?: return
        mutableState.update { state -> state.changeBody(target) { it.toggleTask(index) } }
        tasks.changeInOrder {
            try {
                api.toggleTask(target, shown, index)
            } catch (e: GitHubException) {
                // 読み直せなくても、変えられなかった項目を、変えたように見せない
                mutableState.update { state -> state.changeBody(target) { it.untoggleTask(index, before = shown) } }
                reload()
                throw e
            }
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
) {
    val unresolved: List<Talk>? get() = talks?.filter { it.isUnresolved }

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
