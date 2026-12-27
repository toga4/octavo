package dev.clomie.octavo.feature.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.listing.ItemKind
import dev.clomie.octavo.core.listing.ItemLister
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemSource
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 1 つのリポジトリの Issue の一覧 */
class RepositoryIssuesViewModel(
    repository: RepositoryRef,
    private val api: IssuesApi,
    filterApi: ItemFilterApi,
    /** 初めに絞る条件 */
    filter: ItemFilter = ItemFilter(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(RepositoryIssuesUiState())
    val state: StateFlow<RepositoryIssuesUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val statuses =
        VisibleReader(
            tasks,
            chunkSize = IssuesApi.STATUS_CHUNK,
            read = api::statuses,
            onRead = { read -> mutableState.update { it.copy(statuses = it.statuses + read) } },
        )
    private val lister = ItemLister(repository, ItemKind.Issue, filterApi, tasks, viewModelScope, Source(), filter)

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser) {
            lister.reload()
            statuses.reload()
        }

    fun perform(action: ListingAction) = lister.perform(action)

    private inner class Source : ItemSource<IssueItem> {
        override suspend fun find(
            query: String,
            after: String?,
        ) = api.page(query, after)

        override fun authorOf(item: IssueItem) = item.author

        override fun onVisible(ids: List<String>) = statuses.show(ids)

        override fun onChange(listing: ItemListing<IssueItem>) = mutableState.update { it.copy(listing = listing) }
    }
}

data class RepositoryIssuesUiState(
    val listing: ItemListing<IssueItem> = ItemListing(),
    val statuses: Map<String, IssueStatus> = emptyMap(),
    val progress: Progress = Progress(),
)
