package dev.clomie.octavo.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** [place] にある Project の一覧 */
class ProjectsViewModel(
    private val place: ProjectPlace,
    private val api: ProjectsApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProjectsUiState())
    val state: StateFlow<ProjectsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 次の読み込みで、足りない許可を頼む。タブを横に送って通り過ぎただけで頼まないように、利用者が読み直したときだけにする */
    private var asksScopes = false
    private var pages = pagesOf(isClosed = false)
    private val reader =
        PagedReader(
            tasks,
            key = { it.id },
            load = { page -> pages.page(page) },
            shown = { state.value.list },
            onShow = { list -> mutableState.update { it.copy(list = list) } },
        )

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        if (byUser) asksScopes = true
        tasks.load(isShown = byUser || state.value.list == null) { reader.reload() }
    }

    fun readMore() = reader.readMore()

    /** 閉じたものを見るか、開いているものを見る */
    fun showClosed(isClosed: Boolean) {
        if (isClosed == state.value.isClosed) return
        mutableState.update { it.copy(isClosed = isClosed) }
        pages = pagesOf(isClosed)
        reader.clear()
        tasks.reload(reader::reload)
    }

    private fun pagesOf(isClosed: Boolean) =
        CursorPages { after ->
            val asks = asksScopes
            asksScopes = false
            api.page(place, isClosed, after, asks)
        }
}

data class ProjectsUiState(
    val isClosed: Boolean = false,
    /** まだ読んでいなければ null */
    val list: PagedList<ProjectSummary>? = null,
    val progress: Progress = Progress(),
)
