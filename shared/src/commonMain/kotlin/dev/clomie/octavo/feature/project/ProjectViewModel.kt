package dev.clomie.octavo.feature.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.project.AutomationPause
import dev.clomie.octavo.core.project.EntryAction
import dev.clomie.octavo.core.project.EntryEditor
import dev.clomie.octavo.core.project.ProjectEntry
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 1 つの Project を、選んだ view の見せ方で読む */
class ProjectViewModel(
    private val ref: ProjectRef,
    private val api: ProjectApi,
    itemApi: ProjectItemApi,
    sourceApi: SourceApi,
    /** 初めに見せる view の番号。null か、その番号の view が無ければ、先頭の view を見せる */
    initialView: Int?,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(ProjectUiState(ref, knownTitle = api.knownTitle(ref), viewNumber = initialView))
    val state: StateFlow<ProjectUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val changes =
        InstantChanges(tasks, load = ::loadItems) { items -> mutableState.update { it.copy(items = items) } }

    private val entries =
        EntryEditor(itemApi, changes) { items, entry, change -> items.change(entry, change) }

    private val sources =
        SourceEditing(
            sourceApi,
            tasks,
            reload = { changes.reload() },
            onOpen = { opened -> mutableState.update { it.copy(opened = opened) } },
            onSave = { saved -> mutableState.update { it.copy(sentTo = saved) } },
        )

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す。足りない許可も頼まない */
    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.items == null) { load(asksScopes = byUser) }
    }

    fun perform(action: ProjectAction) {
        when (action) {
            is ProjectAction.Show -> show(action.view)
            is ProjectAction.Add -> add(action)
            is ProjectAction.Change -> entries.perform(action.action)
            is ProjectAction.Edit -> sources.perform(action.action)
            ProjectAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun show(view: ProjectView) {
        val before = state.value.view
        mutableState.update { it.copy(viewNumber = view.number) }
        if (view.filter == before?.filter) return
        clear()
        tasks.reload { load(asksScopes = false) }
    }

    private fun clear() {
        changes.receive(null)
        mutableState.update { it.copy(items = null) }
    }

    private suspend fun load(asksScopes: Boolean) {
        val project = api.load(ref, asksScopes)
        mutableState.update { it.copy(project = project) }
        changes.reload()
    }

    /** 並べ方とまとめ方はすべての項目で決まるため、最後のページまで読む。初めて読むときは、読めた分から見せる */
    private suspend fun loadItems(): ProjectItems {
        val project = checkNotNull(state.value.project)
        val filter =
            state.value.view
                ?.filter
                .orEmpty()
        val isFirst = state.value.items == null
        val items = mutableListOf<ProjectItem>()
        var after: String? = null
        do {
            val page = api.items(project.id, filter, after)
            items += page.firstPage()
            after = page.next
            if (isFirst && after != null) changes.receive(ProjectItems(items.distinctBy { it.id }, isComplete = false))
        } while (after != null)
        // 読んでいる間に並べ替わると、同じ項目を次のページでもう一度読む
        return ProjectItems(items.distinctBy { it.id }, isComplete = true)
    }

    /**
     * 作った下書きを、一覧の最後に足す。
     *
     * GitHub の一覧に入るまでに数秒かかるため、すぐには読み直さず、自動の設定が Status を付けた頃に読む。
     */
    private fun add(action: ProjectAction.Add) {
        val project = state.value.project ?: return
        changes.receive(changes.loaded?.add(action.item))
        val field = action.column?.first?.toField(value = null)
        if (field != null) {
            val value = FieldValue.Selected(listOf(action.column.second))
            entries.perform(EntryAction.SetField(project.entryOf(action.item), field, value))
        }
        viewModelScope.launch {
            delay(AutomationPause)
            refresh(byUser = false)
        }
    }
}

sealed interface ProjectAction {
    data class Show(
        val view: ProjectView,
    ) : ProjectAction

    /** 作った下書きの [item] を並べる */
    data class Add(
        val item: ProjectItem,
        /** board の列に足すときの、列を分ける項目と、その列の値 */
        val column: Pair<ProjectField, FieldOption>?,
    ) : ProjectAction

    data class Change(
        val action: EntryAction,
    ) : ProjectAction

    /** 下書きの題名と本文を書き換える */
    data class Edit(
        val action: SourceAction,
    ) : ProjectAction

    /** [ProjectUiState.sentTo] を受けて、書きかけの文を空にした */
    data object DraftCleared : ProjectAction
}

/** 読んだ所までの項目。Project で並べた順 */
data class ProjectItems(
    val items: List<ProjectItem>,
    val isComplete: Boolean,
) {
    internal fun add(item: ProjectItem) = copy(items = items + item)

    /** [entry] の項目を [change] したもの。GitHub の一覧と同じく、しまったものは並べない */
    internal fun change(
        entry: ProjectEntry,
        change: (ProjectEntry) -> ProjectEntry?,
    ) = copy(
        items =
            items.mapNotNull { item ->
                if (item.id != entry.id) return@mapNotNull item
                val changed = change(entry.copy(values = item.values))
                changed?.takeUnless { it.isArchived }?.let { item.copy(values = it.values) }
            },
    )
}

data class ProjectUiState(
    val ref: ProjectRef,
    val project: Project? = null,
    private val viewNumber: Int? = null,
    /** まだ読んでいなければ null */
    val items: ProjectItems? = null,
    /** 書き換えるために読んだ下書き。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 保存し終えた下書き。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    val progress: Progress = Progress(),
    /** 一覧などで読んだ題名。読んでいなければ null */
    private val knownTitle: String? = null,
) {
    /** まだ分からなければ null */
    val title: String? get() = project?.title ?: knownTitle

    /** 一覧の上に進行を見せる。続きを読んでいる間は、一覧の終わりの行で見せる */
    val isReading: Boolean
        get() {
            if (items == null) return progress.isLoading || progress.error == null
            return items.isComplete && progress.isLoading
        }

    /** 見せている view */
    val view: ProjectView? get() = project?.views?.run { find { it.number == viewNumber } ?: firstOrNull() }
}
