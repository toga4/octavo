package dev.clomie.octavo.feature.packages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 利用者か organization の [owner] が持つ、Package の一覧 */
class PackagesViewModel(
    private val owner: String,
    private val isOrganization: Boolean,
    private val api: PackagesApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PackagesUiState())
    val state: StateFlow<PackagesUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 種類を切り替えたときに、読み直さずに見せる */
    private var firstPages = emptyMap<PackageType, ListPage<PackageItem>>()
    private val reader = PagedReader(tasks, { it.id }, ::read, { state.value.list }, ::show)

    /**
     * どの種類があるかは、すべての種類を読むまで分からない。
     *
     * [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す。足りない許可も頼まない。
     */
    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.list == null) {
            firstPages = api.firstPages(owner, isOrganization, asksScopes = byUser)
            val types = firstPages.filterValues { it.items.isNotEmpty() }.keys.toList()
            val type = state.value.type
            mutableState.update { it.copy(types = types) }
            if (type !in types) select(types.firstOrNull())
            reader.reload()
        }
    }

    fun readMore() = reader.readMore()

    fun showType(type: PackageType) {
        if (type == state.value.type) return
        select(type)
        tasks.reload(reader::reload)
    }

    private fun select(type: PackageType?) {
        mutableState.update { it.copy(type = type) }
        reader.clear()
    }

    private suspend fun read(page: Int): ListPage<PackageItem> {
        val type = state.value.type ?: return ListPage(emptyList(), hasMore = false)
        return if (page == 1) firstPages.getValue(type) else api.page(owner, isOrganization, type, page)
    }

    private fun show(list: PagedList<PackageItem>?) = mutableState.update { it.copy(list = list) }
}

data class PackagesUiState(
    /** Package のある種類 */
    val types: List<PackageType> = emptyList(),
    /** 見せている種類。まだ読んでいないか、1 つも無ければ null */
    val type: PackageType? = null,
    /** まだ読んでいなければ null */
    val list: PagedList<PackageItem>? = null,
    val progress: Progress = Progress(),
)
