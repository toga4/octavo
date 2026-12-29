package dev.clomie.octavo.feature.pulls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.listing.learnOwners
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PullsViewModel(
    private val api: PullsApi,
    private val notes: JsonFile<Notes>,
    private val filter: JsonFile<RepositoryFilter>,
    private val owners: OwnerApi,
) : ViewModel() {
    val state: StateFlow<PullsUiState>
        field = MutableStateFlow(PullsUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    private val statuses =
        VisibleReader(
            tasks,
            chunkSize = PullsApi.STATUS_CHUNK,
            read = { ids ->
                api.statuses(ids, known = state.value.statuses.keys) { read ->
                    state.update { it.copy(statuses = it.statuses + read) }
                }
            },
        )

    init {
        viewModelScope.launch {
            notes.state.collect { saved -> state.update { it.copy(notes = saved) } }
        }
        viewModelScope.launch {
            filter.state.collect { saved -> state.update { it.copy(filter = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.lists == null) { load() }

    /** 画面を開く前に、一覧と、初めに見える行の状態を読む。読み終えていれば、何もしない */
    fun preload() {
        if (state.value.lists != null) return
        tasks.load(isShown = false) {
            load()
            val shown =
                state.value.lists
                    ?.mine
                    .orEmpty()
                    .filter { filter.state.value.shows(it.ref.repository) }
            statuses.prepare(shown.map { it.id })
        }
    }

    private suspend fun load() {
        val lists = api.lists()
        state.update { it.copy(lists = lists) }
        statuses.reload()
        filter.learnOwners(lists.mine + lists.requested, owners)
    }

    /** [ids] の行が画面に見えた */
    fun show(ids: List<String>) = statuses.show(ids)

    fun changeFilter(transform: (RepositoryFilter) -> RepositoryFilter) =
        tasks.runAlongside { filter.update(transform) }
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
