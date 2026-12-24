package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PullViewModel(
    private val ref: PullRequestRef,
    private val api: PullApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.pull == null) { reload() }

    fun perform(action: PullAction) {
        val pull = state.value.pull ?: return
        tasks.change {
            api.perform(action, pull)
            reload()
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
    val progress: Progress = Progress(),
) {
    val error: String? get() = progress.error ?: pull?.error
}
