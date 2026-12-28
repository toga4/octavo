package dev.clomie.octavo.feature.project

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** 端末に残す、Project に足す下書きの書きかけ */
@Serializable
data class ProjectDraft(
    val project: ProjectRef,
    val title: String = "",
    val body: String = "",
)

/** ほかの Project に書いた文が混ざらないように、Project ごとに残す */
@Serializable
data class ProjectDrafts(
    private val drafts: List<ProjectDraft> = emptyList(),
) {
    fun of(project: ProjectRef): ProjectDraft = drafts.find { it.project == project } ?: ProjectDraft(project)

    fun put(draft: ProjectDraft) = ProjectDrafts(drafts.filterNot { it.project == draft.project } + draft)
}

/** [project] に、Issue にする前の下書きを書いて足す */
class NewDraftViewModel(
    private val project: ProjectRef,
    private val api: ProjectApi,
    private val file: JsonFile<ProjectDrafts>,
) : ViewModel() {
    /** この画面が最後に読んだか書いた、端末の書きかけ */
    private var known = file.state.value.of(project)

    private val mutableState = MutableStateFlow(NewDraftUiState(known))
    val state: StateFlow<NewDraftUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    fun perform(action: NewDraftAction) {
        when (action) {
            NewDraftAction.Open -> open()
            is NewDraftAction.Write -> change { it.write(action.title, action.body) }
            is NewDraftAction.Create -> create(action)
            NewDraftAction.Added -> mutableState.update { it.copy(created = null) }
        }
    }

    /** 同じ Project の画面が重なっていると、別の画面が書きかけを変えていることがある */
    private fun open() {
        val saved = file.state.value.of(project)
        if (saved == known) return
        known = saved
        mutableState.update { it.replace(saved) }
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun change(transform: (NewDraftUiState) -> NewDraftUiState) {
        val before = state.value
        val after = transform(before)
        mutableState.value = after
        if (after.draft != before.draft) {
            tasks.runAlongside {
                file.update { it.put(after.draft) }
                known = after.draft
            }
        }
    }

    private fun create(action: NewDraftAction.Create) {
        val title = action.title.trim()
        if (title.isEmpty() || !state.value.canCreate) return
        tasks.change {
            val item = api.createDraft(action.projectId, title, action.body)
            // 端末から書きかけを消せなくても、同じ下書きを 2 つ作らせない
            change { it.replace(ProjectDraft(project)).copy(created = item) }
        }
    }
}

sealed interface NewDraftAction {
    /** 入力欄を開いた */
    data object Open : NewDraftAction

    /** 書きかけの文を変える */
    data class Write(
        val title: String,
        val body: String,
    ) : NewDraftAction

    data class Create(
        val projectId: String,
        val title: String,
        val body: String,
    ) : NewDraftAction

    /** [NewDraftUiState.created] を、一覧に足した */
    data object Added : NewDraftAction
}

data class NewDraftUiState(
    val draft: ProjectDraft,
    /** アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int = 0,
    val progress: Progress = Progress(),
    /** 作った下書き。一覧に足すまで残す */
    val created: ProjectItem? = null,
) {
    val canCreate: Boolean get() = !progress.isChanging && created == null

    internal fun write(
        title: String,
        body: String,
    ): NewDraftUiState = copy(draft = draft.copy(title = title, body = body))

    /** 入力欄の文も [next] に入れ替える */
    internal fun replace(next: ProjectDraft): NewDraftUiState = copy(draft = next, replaceCount = replaceCount + 1)
}
