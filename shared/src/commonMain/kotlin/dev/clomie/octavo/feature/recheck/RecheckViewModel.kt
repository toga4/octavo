package dev.clomie.octavo.feature.recheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RecheckViewModel(
    private val ref: PullRequestRef,
    private val api: CommitsApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RecheckUiState(ref))
    val state: StateFlow<RecheckUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.commits == null) {
            val commits = api.load(ref)
            mutableState.update { it.copy(commits = commits) }
        }
}

data class RecheckUiState(
    val ref: PullRequestRef,
    /** 新しい順のコミット。まだ読んでいなければ null */
    val commits: List<Commit>? = null,
    val progress: Progress = Progress(),
)
