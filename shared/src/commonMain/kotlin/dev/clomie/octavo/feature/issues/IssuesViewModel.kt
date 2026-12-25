package dev.clomie.octavo.feature.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class IssuesViewModel(
    private val api: IssuesApi,
    private val filter: JsonFile<RepositoryFilter>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(IssuesUiState())
    val state: StateFlow<IssuesUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            filter.state.collect { saved -> mutableState.update { it.copy(filter = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.lists == null) {
            val lists = api.lists()
            mutableState.update { it.copy(lists = lists) }
            loadStatuses(lists)
        }

    fun changeFilter(transform: (RepositoryFilter) -> RepositoryFilter) =
        tasks.runAlongside { filter.update(transform) }

    private suspend fun loadStatuses(lists: IssueLists) =
        coroutineScope {
            (lists.assigned + lists.created).map { it.id }.distinct().chunked(STATUS_CHUNK).forEach { ids ->
                launch {
                    val loaded = api.statuses(ids)
                    mutableState.update { it.copy(statuses = it.statuses + loaded) }
                }
            }
        }

    private companion object {
        const val STATUS_CHUNK = 50
    }
}

data class IssuesUiState(
    val lists: IssueLists? = null,
    val statuses: Map<String, IssueStatus> = emptyMap(),
    val filter: RepositoryFilter = RepositoryFilter(),
    val progress: Progress = Progress(),
) {
    val error: String? get() = progress.error ?: lists?.error
}
