package dev.clomie.octavo.feature.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PullRequestRef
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
}
