package dev.clomie.octavo.feature.pulls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PullsViewModel(
    private val api: PullsApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullsState())
    val state: StateFlow<PullsState> = mutableState.asStateFlow()

    private var loading: Job? = null

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        mutableState.update { it.copy(isLoading = byUser || it.lists == null) }
        if (loading?.isActive == true) return
        loading =
            viewModelScope.launch {
                mutableState.update { it.copy(error = null) }
                try {
                    val lists = api.lists()
                    mutableState.update { it.copy(lists = lists) }
                    loadStatuses(lists)
                } catch (e: GitHubException) {
                    mutableState.update { it.copy(error = e.message) }
                } finally {
                    mutableState.update { it.copy(isLoading = false) }
                }
            }
    }

    private suspend fun loadStatuses(lists: PullLists) =
        coroutineScope {
            (lists.mine + lists.requested).map { it.id }.distinct().chunked(STATUS_CHUNK).forEach { ids ->
                launch {
                    val loaded = api.statuses(ids)
                    mutableState.update { it.copy(statuses = it.statuses + loaded) }
                }
            }
        }

    private companion object {
        /** 1 回に多く読むと、GitHub が時間切れで失敗することがある */
        const val STATUS_CHUNK = 10
    }
}

data class PullsState(
    val lists: PullLists? = null,
    val statuses: Map<String, PullStatus> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null,
)
