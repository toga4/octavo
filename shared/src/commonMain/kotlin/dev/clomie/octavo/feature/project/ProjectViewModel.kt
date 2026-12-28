package dev.clomie.octavo.feature.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 1 つの Project を、選んだ view の見せ方で読む */
class ProjectViewModel(
    private val ref: ProjectRef,
    private val api: ProjectApi,
    /** 初めに見せる view の番号。null か、その番号の view が無ければ、先頭の view を見せる */
    initialView: Int?,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProjectUiState(ref, viewNumber = initialView))
    val state: StateFlow<ProjectUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す。足りない許可も頼まない */
    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.items == null) { load(asksScopes = byUser) }
    }

    fun show(view: ProjectView) {
        val before = state.value.view
        mutableState.update { it.copy(viewNumber = view.number) }
        if (view.filter == before?.filter) return
        mutableState.update { it.copy(items = null) }
        tasks.reload { load(asksScopes = false) }
    }

    private suspend fun load(asksScopes: Boolean) {
        val project = api.load(ref, asksScopes)
        mutableState.update { it.copy(project = project) }
        readItems(
            project,
            state.value.view
                ?.filter
                .orEmpty(),
        )
    }

    /** 並べ方とまとめ方はすべての項目で決まるため、最後のページまで読む。初めて読むときは、読めた分から見せる */
    private suspend fun readItems(
        project: Project,
        filter: String,
    ) {
        val isFirst = state.value.items == null
        val items = mutableListOf<ProjectItem>()
        var after: String? = null
        do {
            val page = api.items(project.id, filter, after)
            items += page.firstPage()
            after = page.next
            if (isFirst || after == null) {
                // 読んでいる間に並べ替わると、同じ項目を次のページでもう一度読む
                val shown = ProjectItems(items.distinctBy { it.id }, isComplete = after == null)
                mutableState.update { it.copy(items = shown) }
            }
        } while (after != null)
    }
}

/** 読んだ所までの項目。Project で並べた順 */
data class ProjectItems(
    val items: List<ProjectItem>,
    val isComplete: Boolean,
)

data class ProjectUiState(
    val ref: ProjectRef,
    val project: Project? = null,
    private val viewNumber: Int? = null,
    /** まだ読んでいなければ null */
    val items: ProjectItems? = null,
    val progress: Progress = Progress(),
) {
    /** 一覧の上に進行を見せる。続きを読んでいる間は、一覧の終わりの行で見せる */
    val isReading: Boolean
        get() {
            if (items == null) return progress.isLoading || progress.error == null
            return items.isComplete && progress.isLoading
        }

    /** 見せている view */
    val view: ProjectView? get() = project?.views?.run { find { it.number == viewNumber } ?: firstOrNull() }
}
