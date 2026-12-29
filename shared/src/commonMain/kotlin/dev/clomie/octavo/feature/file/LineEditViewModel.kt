package dev.clomie.octavo.feature.file

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.commit.LineEdit
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** ファイルの選んだ行を直し、GitHub にコミットする */
class LineEditViewModel(
    private val api: CommitApi,
    private val drafts: JsonFile<EditDrafts>,
) : ViewModel() {
    val state: StateFlow<LineEditUiState>
        field = MutableStateFlow(LineEditUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    fun perform(action: LineEditAction) {
        when (action) {
            is LineEditAction.Open -> open(action.file, action.lines)
            is LineEditAction.Write -> write(action.text, action.message)
            is LineEditAction.SetNewBranch -> state.update { it.copy(isNewBranch = action.isNew) }
            LineEditAction.Commit -> commit()
            LineEditAction.Close -> state.value = LineEditUiState()
            LineEditAction.Shown -> state.update { it.copy(committed = null) }
        }
    }

    private fun open(
        file: OpenedFile,
        lines: LineRange,
    ) {
        val before = file.code?.sourceOf(lines) ?: return
        state.value =
            LineEditUiState(
                drafts.state.value.continuing(EditDraft(file.place, lines, before)),
                file.commit,
                // 既定のブランチは保護していることが多く、直接のコミットは取り消しにくい
                isNewBranch = file.isDefaultBranch,
            )
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun write(
        text: String,
        message: String,
    ) {
        val before = state.value.draft ?: return
        val after = before.copy(text = text, message = message)
        if (after == before) return
        state.update { it.copy(draft = after) }
        tasks.runAlongside { drafts.update { it.with(after) } }
    }

    private fun commit() {
        val shown = state.value
        val draft = shown.draft ?: return
        val viewed = draft.place.revision ?: return
        if (!shown.canCommit) return
        tasks.change {
            val branch = if (shown.isNewBranch) newBranch(draft, shown.commit) else viewed
            val edit = LineEdit(draft.place, shown.commit, draft.lines, draft.replacement)
            val commit = api.commit(edit, branch, headline = draft.message.trim().ifEmpty { draft.defaultMessage })
            state.value = LineEditUiState(committed = Committed(branch, commit, shown.isNewBranch))
            drafts.update { it.with(draft.copy(text = draft.before, message = "")) }
        }
    }

    /** コミットに失敗してからやり直すときは、前に作ったブランチを使う */
    private suspend fun newBranch(
        draft: EditDraft,
        commit: String,
    ): String =
        state.value.createdBranch
            ?: api.createBranch(draft.place.repository, commit).also { name ->
                state.update { it.copy(createdBranch = name) }
            }
}

/** すべて消したら、空の行を残さずに、選んだ行を消す */
private val EditDraft.replacement: List<String> get() = if (text.isEmpty()) emptyList() else text.split('\n')

/** GitHub の Web が、書かなかったときに使うコミットの文 */
internal val EditDraft.defaultMessage: String get() = "Update ${place.name}"

sealed interface LineEditAction {
    /** [file] の [lines] を直し始める */
    data class Open(
        val file: OpenedFile,
        val lines: LineRange,
    ) : LineEditAction

    /** 書きかけの文を変える */
    data class Write(
        val text: String,
        val message: String,
    ) : LineEditAction

    /** 新しいブランチを作ってコミットするかを選ぶ */
    data class SetNewBranch(
        val isNew: Boolean,
    ) : LineEditAction

    data object Commit : LineEditAction

    data object Close : LineEditAction

    /** [LineEditUiState.committed] を画面に見せた */
    data object Shown : LineEditAction
}

/** 作り終えたコミット */
data class Committed(
    val branch: String,
    val commit: String,
    val isNewBranch: Boolean,
)

data class LineEditUiState(
    /** 直している行。直していなければ null */
    val draft: EditDraft? = null,
    /** 行の番号が合うコミット */
    val commit: String = "",
    /** 見ているブランチではなく、新しいブランチにコミットする */
    val isNewBranch: Boolean = false,
    /** コミットする前に作ったブランチ */
    val createdBranch: String? = null,
    val progress: Progress = Progress(),
    /** 作り終えたコミット。画面に見せるまで残す */
    val committed: Committed? = null,
) {
    val canCommit: Boolean get() = draft != null && draft.text != draft.before && !progress.isChanging
}
