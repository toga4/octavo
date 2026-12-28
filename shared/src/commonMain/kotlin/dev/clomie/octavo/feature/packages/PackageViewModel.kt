package dev.clomie.octavo.feature.packages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 1 つの Package と、その版の一覧 */
class PackageViewModel(
    private val ref: PackageRef,
    private val api: PackagesApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PackageUiState(ref))
    val state: StateFlow<PackageUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val reader =
        PagedReader(
            tasks,
            key = { it.id },
            load = { page -> api.versions(checkNotNull(state.value.item), page) },
            shown = { state.value.versions },
            onShow = { versions -> mutableState.update { it.copy(versions = versions) } },
        )

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す。足りない許可も頼まない */
    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.versions == null) {
            val item = api.find(ref, asksScopes = byUser)
            mutableState.update { it.copy(item = item) }
            reader.reload()
        }
    }

    fun readMore() = reader.readMore()

    fun showUntagged(isOn: Boolean) = mutableState.update { it.copy(showsUntagged = isOn) }
}

data class PackageUiState(
    val ref: PackageRef,
    val item: PackageItem? = null,
    /** 読んだ所までの、すべての版 */
    val versions: PagedList<PackageVersion>? = null,
    /** container で、タグの無い版も見せる。1 つのタグが指すものの部品であることが多いため、初めは隠す */
    val showsUntagged: Boolean = false,
    val progress: Progress = Progress(),
) {
    val hasTags: Boolean get() = ref.type == PackageType.Container

    val shown: PagedList<PackageVersion>?
        get() =
            if (hasTags && !showsUntagged) {
                versions?.copy(items = versions.items.filter { it.tags.isNotEmpty() })
            } else {
                versions
            }
}
