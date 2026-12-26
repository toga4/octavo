package dev.clomie.octavo.feature.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** フォロワーなど、1 つの集まりの一覧 */
class PeopleViewModel(
    login: String,
    group: PeopleGroup,
    api: CrowdApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PeopleUiState())
    val state: StateFlow<PeopleUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val pages = CursorPages { after -> api.page(login, group, after) }
    private val reader =
        PagedReader(
            tasks,
            key = { it.actor.name },
            load = pages::page,
            shown = { state.value.list },
            onShow = { list -> mutableState.update { it.copy(list = list) } },
        )

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser) { reader.reload() }

    /** 一覧の最後が画面に入った */
    fun readMore() = reader.readMore()
}

data class PeopleUiState(
    /** まだ読んでいなければ null */
    val list: PagedList<PersonItem>? = null,
    val progress: Progress = Progress(),
) {
    val isLoading: Boolean get() = progress.isLoading || (list == null && progress.error == null)
}
