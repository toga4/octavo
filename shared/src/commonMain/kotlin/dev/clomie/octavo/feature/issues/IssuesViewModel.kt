package dev.clomie.octavo.feature.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.learnOwners
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class IssuesViewModel(
    private val api: IssuesApi,
    private val filter: JsonFile<RepositoryFilter>,
    private val owners: OwnerApi,
) : ViewModel() {
    val state: StateFlow<IssuesUiState>
        field = MutableStateFlow(IssuesUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            filter.state.collect { saved -> state.update { it.copy(filter = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.lists == null) {
            val lists = api.lists()
            state.update { it.copy(lists = lists) }
            coroutineScope {
                launch { filter.learnOwners(lists.assigned + lists.created, owners) }
                loadStatuses(lists)
            }
        }

    /** 画面を開く前に、一覧を読む。読み終えていれば、何もしない */
    fun preload() {
        if (state.value.lists == null) refresh(byUser = false)
    }

    fun changeFilter(transform: (RepositoryFilter) -> RepositoryFilter) =
        tasks.runAlongside { filter.update(transform) }

    private suspend fun loadStatuses(lists: IssueLists) =
        coroutineScope {
            (lists.assigned + lists.created).map { it.id }.distinct().chunked(IssuesApi.STATUS_CHUNK).forEach { ids ->
                launch {
                    val loaded = api.statuses(ids)
                    state.update { it.copy(statuses = it.statuses + loaded) }
                }
            }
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
