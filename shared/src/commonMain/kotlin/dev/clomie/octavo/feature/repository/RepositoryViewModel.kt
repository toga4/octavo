package dev.clomie.octavo.feature.repository

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** リポジトリの画面の見出し。タブの中身は、それぞれの ViewModel が持つ */
class RepositoryViewModel(
    private val ref: RepositoryRef,
    private val api: RepositoryApi,
    private val pinned: JsonFile<PinnedRepositories>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(RepositoryUiState(ref))
    val state: StateFlow<RepositoryUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            pinned.state.collect { saved -> mutableState.update { it.copy(pinned = saved) } }
        }
    }

    /** 見出しは変わらないため、読めるまで読む */
    fun refresh() {
        if (state.value.head != null) return
        tasks.load(isShown = false) {
            val head = api.head(ref)
            mutableState.update { it.copy(head = head) }
        }
    }

    /** 一覧の上に固定するか、固定をやめる */
    fun togglePin() {
        val head = state.value.head ?: return
        tasks.runAlongside { pinned.update { it.toggle(head.ref) } }
    }
}

data class RepositoryUiState(
    /** 開くときに渡した場所 */
    private val opened: RepositoryRef,
    val head: RepositoryHead? = null,
    private val pinned: PinnedRepositories = PinnedRepositories(),
    val progress: Progress = Progress(),
) {
    val ref: RepositoryRef get() = head?.ref ?: opened

    /** 読み終えるまでは、頭文字で見分ける */
    val owner: Actor get() = head?.owner ?: Actor(opened.owner, avatarUrl = null, isPerson = true)
    val isPinned: Boolean get() = ref in pinned
}
