package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.markdown.untoggleTask
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PullViewModel(
    private val ref: PullRequestRef,
    private val api: PullApi,
    private val notes: JsonFile<Notes>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            notes.state.collect { saved ->
                mutableState.update { it.copy(noteCount = saved.of(ref).unhanded().size) }
            }
        }
    }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.pull == null) { reload() }

    fun perform(action: PullAction) {
        val pull = state.value.pull ?: return
        tasks.change {
            api.perform(action, pull)
            reload()
        }
    }

    /** 本文の [index] 番目のチェックボックスを切り替える。続けて押せるように、GitHub の応答を待たずに見せる */
    fun toggleTask(index: Int) {
        val pull = state.value.pull ?: return
        val body = pull.editableBody ?: return
        mutableState.update { it.copy(pull = pull.copy(body = pull.body.toggleTask(index))) }
        tasks.changeInOrder {
            try {
                api.toggleTask(body, shown = pull.body, index)
            } catch (e: GitHubException) {
                // 読み直せなくても、変えられなかった項目を、変えたように見せない
                mutableState.update { state ->
                    state.copy(pull = state.pull?.let { it.copy(body = it.body.untoggleTask(index, pull.body)) })
                }
                reload()
                throw e
            }
        }
    }

    private suspend fun reload() {
        val pull = api.load(ref)
        mutableState.update { it.copy(pull = pull) }
    }
}

data class PullUiState(
    val ref: PullRequestRef,
    val pull: Pull? = null,
    /** この PR に書いて、まだ渡していないコメントの数 */
    val noteCount: Int = 0,
    val progress: Progress = Progress(),
) {
    val error: String? get() = progress.error ?: pull?.error
}
