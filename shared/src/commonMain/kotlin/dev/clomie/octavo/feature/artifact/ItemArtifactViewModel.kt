package dev.clomie.octavo.feature.artifact

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ItemArtifactViewModel(
    private val ref: ItemArtifactRef,
    private val api: ItemArtifactApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ItemArtifactUiState(ref, knownName = api.knownName(ref)))
    val state: StateFlow<ItemArtifactUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.loaded == null) {
            val loaded = api.load(ref)
            mutableState.update { it.copy(loaded = loaded) }
        }
}

data class ItemArtifactUiState(
    val ref: ItemArtifactRef,
    val loaded: LoadedArtifact? = null,
    val progress: Progress = Progress(),
    /** 一覧で読んだ名前。読んでいなければ null */
    private val knownName: String? = null,
) {
    /** まだ分からなければ null */
    val name: String? get() = loaded?.artifact?.name ?: knownName

    /** まだ読んでいないため、一覧で読んだ名前だけを見せる */
    internal val showsOnlyName: Boolean get() = loaded == null && knownName != null
}
