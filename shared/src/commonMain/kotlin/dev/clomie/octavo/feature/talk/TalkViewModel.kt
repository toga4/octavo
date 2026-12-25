package dev.clomie.octavo.feature.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.toggleTask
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
        val body = post.editableBody ?: return
        mutableState.update { it.copy(talks = it.talks?.replace(post, post.copy(body = post.body.toggleTask(index)))) }
        tasks.changeInOrder {
            try {
                api.toggleTask(body, shown = post.body, index)
            } catch (e: GitHubException) {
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

private fun List<Talk>.replace(
    old: Post,
    new: Post,
) = map { talk -> talk.copy(posts = talk.posts.map { if (it == old) new else it }) }

data class TalkUiState(
    val ref: PullRequestRef,
    val talks: List<Talk>? = null,
    val progress: Progress = Progress(),
) {
    val unresolved: List<Talk>? get() = talks?.filter { it.isUnresolved }
}
