package dev.clomie.octavo.feature.pulls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.listing.ItemKind
import dev.clomie.octavo.core.listing.ItemLister
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemSource
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 1 つのリポジトリの PR の一覧 */
class RepositoryPullsViewModel(
    repository: RepositoryRef,
    private val api: PullsApi,
    filterApi: ItemFilterApi,
    notes: JsonFile<Notes>,
    /** 初めに絞る条件 */
    filter: ItemFilter = ItemFilter(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(RepositoryPullsUiState())
    val state: StateFlow<RepositoryPullsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val statuses =
        VisibleReader(
            tasks,
            chunkSize = PullsApi.STATUS_CHUNK,
            read = api::statuses,
            onRead = { read -> mutableState.update { it.copy(statuses = it.statuses + read) } },
        )
    private val lister = ItemLister(repository, ItemKind.Pull, filterApi, tasks, viewModelScope, Source(), filter)

    init {
        viewModelScope.launch {
            notes.state.collect { saved -> mutableState.update { it.copy(notes = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser) {
            lister.reload()
            statuses.reload()
        }

    fun perform(action: ListingAction) = lister.perform(action)

    private inner class Source : ItemSource<PullItem> {
        override suspend fun find(
            query: String,
            after: String?,
        ) = api.page(query, after)

        override fun authorOf(item: PullItem) = item.author

        override fun onVisible(ids: List<String>) = statuses.show(ids)

        override fun onChange(listing: ItemListing<PullItem>) = mutableState.update { it.copy(listing = listing) }
    }
}

data class RepositoryPullsUiState(
    val listing: ItemListing<PullItem> = ItemListing(),
    val statuses: Map<String, PullStatus> = emptyMap(),
    val notes: Notes = Notes(),
    val progress: Progress = Progress(),
)
