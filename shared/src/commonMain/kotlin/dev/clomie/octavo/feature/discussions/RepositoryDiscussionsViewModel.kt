package dev.clomie.octavo.feature.discussions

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
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 1 つのリポジトリの Discussion の一覧 */
class RepositoryDiscussionsViewModel(
    repository: RepositoryRef,
    private val api: DiscussionsApi,
    filterApi: ItemFilterApi,
    /** 初めに絞る条件 */
    filter: ItemFilter = ItemFilter(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(RepositoryDiscussionsUiState())
    val state: StateFlow<RepositoryDiscussionsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val lister =
        ItemLister(repository, ItemKind.Discussion, filterApi, tasks, viewModelScope, Source(), filter)

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser) { lister.reload() }

    fun perform(action: ListingAction) = lister.perform(action)

    private inner class Source : ItemSource<DiscussionItem> {
        override suspend fun find(
            query: String,
            after: String?,
        ) = api.page(query, after)

        override fun authorOf(item: DiscussionItem) = item.author

        /** 行に見せるものは、一覧と一緒にすべて読んでいる */
        override fun onVisible(ids: List<String>) = Unit

        override fun onChange(listing: ItemListing<DiscussionItem>) = mutableState.update { it.copy(listing = listing) }
    }
}

data class RepositoryDiscussionsUiState(
    val listing: ItemListing<DiscussionItem> = ItemListing(),
    val progress: Progress = Progress(),
)
