package dev.clomie.octavo.feature.repositories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RepositoriesViewModel(
    private val api: RepositoriesApi,
    private val pinned: JsonFile<PinnedRepositories>,
) : ViewModel() {
    val state: StateFlow<RepositoriesUiState>
        field = MutableStateFlow(RepositoriesUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    private val statuses =
        VisibleReader(
            tasks,
            chunkSize = 2,
            read = { ids ->
                api.statuses(ids, known = state.value.statuses.keys) { read ->
                    state.update { it.copy(statuses = it.statuses + read) }
                }
            },
        )

    init {
        viewModelScope.launch {
            pinned.state.collect { saved -> state.update { it.copy(pinned = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.items == null) { load() }

    /** 画面を開く前に、一覧と、初めに見える行の状態を読む。読み終えていれば、何もしない */
    fun preload() {
        if (state.value.items != null) return
        tasks.load(isShown = false) {
            load()
            val (pinned, others) = state.value.find(word = "")
            statuses.prepare((pinned + others).map { it.id })
        }
    }

    private suspend fun load() {
        val items = api.list(pinned.state.value.repositories)
        state.update { it.copy(items = items) }
        statuses.reload()
    }

    /** [ids] の行が画面に見えた。数が多いと GitHub が計算に数秒かけるため、状態は見えた分だけを読む */
    fun show(ids: List<String>) = statuses.show(ids)
}

data class RepositoriesUiState(
    val items: List<RepositoryItem>? = null,
    val statuses: Map<String, RepositoryStatus> = emptyMap(),
    val pinned: PinnedRepositories = PinnedRepositories(),
    val progress: Progress = Progress(),
) {
    /** 名前が [word] を含むリポジトリを、上に固定したものと、残りに分ける */
    fun find(word: String): Pair<List<RepositoryItem>, List<RepositoryItem>> =
        items.orEmpty().filter { "${it.ref}".contains(word, ignoreCase = true) }.partition { it.ref in pinned }
}
