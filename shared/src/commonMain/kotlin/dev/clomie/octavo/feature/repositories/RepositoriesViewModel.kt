package dev.clomie.octavo.feature.repositories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RepositoriesViewModel(
    private val api: RepositoriesApi,
    private val pinned: JsonFile<PinnedRepositories>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RepositoriesUiState())
    val state: StateFlow<RepositoriesUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 画面に見えている行 */
    private var visible = emptyList<String>()

    /** 最後に一覧を読んでから、状態を読み始めたリポジトリ */
    private val requested = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            pinned.state.collect { saved -> mutableState.update { it.copy(pinned = saved) } }
        }
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.items == null) {
            val items = api.list(pinned.state.value.repositories)
            mutableState.update { it.copy(items = items) }
            requested.clear()
            readStatuses()
        }

    /** [ids] の行が画面に見えた。数が多いと GitHub が計算に数秒かけるため、状態は見えた分だけを読む */
    fun show(ids: List<String>) {
        visible = ids
        readStatuses()
    }

    private fun readStatuses() {
        val ids = visible.filter { it !in requested }
        if (ids.isEmpty()) return
        requested += ids
        // 状態が読めなくても、一覧は使える。もう一度見えたときに読み直す
        tasks.readAlongside(onFailure = { requested -= ids.toSet() }) {
            val loaded = api.statuses(ids)
            mutableState.update { it.copy(statuses = it.statuses + loaded) }
        }
    }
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
