package dev.clomie.octavo.feature.pulls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.learnOwners
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PullsViewModel(
    private val api: PullsApi,
    private val notes: JsonFile<Notes>,
    private val filter: JsonFile<RepositoryFilter>,
    private val owners: OwnerApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullsUiState())
    val state: StateFlow<PullsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            notes.state.collect { saved -> mutableState.update { it.copy(notes = saved) } }
        }
        viewModelScope.launch {
            filter.state.collect { saved -> mutableState.update { it.copy(filter = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.lists == null) {
            val lists = api.lists()
            mutableState.update { it.copy(lists = lists) }
            coroutineScope {
                launch { filter.learnOwners(lists.mine + lists.requested, owners) }
                loadStatuses(lists)
            }
        }

    fun changeFilter(transform: (RepositoryFilter) -> RepositoryFilter) =
        tasks.runAlongside { filter.update(transform) }

    private suspend fun loadStatuses(lists: PullLists) =
        coroutineScope {
            (lists.mine + lists.requested).map { it.id }.distinct().chunked(PullsApi.STATUS_CHUNK).forEach { ids ->
                launch {
                    val loaded = api.statuses(ids)
                    mutableState.update { it.copy(statuses = it.statuses + loaded) }
                }
            }
        }
}

data class PullsUiState(
    val lists: PullLists? = null,
    val statuses: Map<String, PullStatus> = emptyMap(),
    val notes: Notes = Notes(),
    val filter: RepositoryFilter = RepositoryFilter(),
    val progress: Progress = Progress(),
) {
    val error: String? get() = progress.error ?: lists?.error
}
