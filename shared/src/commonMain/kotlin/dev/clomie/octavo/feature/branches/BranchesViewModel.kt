package dev.clomie.octavo.feature.branches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.TypingPause
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Instant

class BranchesViewModel(
    private val repository: RepositoryRef,
    view: BranchView,
    private val api: BranchesApi,
    refApi: RefApi,
) : ViewModel() {
    val state: StateFlow<BranchesUiState>
        field = MutableStateFlow(BranchesUiState(view))

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** ブランチが多すぎて、名前で探さないと、すべてを読めない */
    private var isLarge = false
    private val typing = TypingPause(viewModelScope)
    private val details =
        VisibleReader(tasks, DETAIL_CHUNK) { ids ->
            val default = state.value.list?.defaultBranch ?: return@VisibleReader
            val read = api.details(repository, ids, default)
            state.update { it.copy(details = it.details + read) }
        }
    private val sources =
        ChoiceFinder(
            viewModelScope,
            search = { word -> refApi.branches(repository, word).map(::NameChoice) },
            onShow = { found -> changeDraft { it.copy(sources = found) } },
        )

    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser) { read() }

    fun perform(action: BranchesAction) {
        when (action) {
            is BranchesAction.Show -> state.update { it.copy(view = action.view) }
            is BranchesAction.Search -> search(action.words)
            is BranchesAction.See -> see(action.ids)
            is BranchesAction.Delete -> delete(action.branch)
            is NewBranchAction -> perform(action)
        }
    }

    private fun perform(action: NewBranchAction) {
        when (action) {
            NewBranchAction.Open -> state.update { it.copy(draft = it.list?.defaultBranch?.let(::NewBranch)) }
            NewBranchAction.Close -> state.update { it.copy(draft = null) }
            is NewBranchAction.FindSources -> sources.find(action.word)
            is NewBranchAction.PickSource -> changeDraft { it.copy(source = action.name) }
            is NewBranchAction.Create -> create(action.name)
        }
    }

    private fun changeDraft(transform: (NewBranch) -> NewBranch) =
        state.update { it.copy(draft = it.draft?.let(transform)) }

    /** すべてを読んでいれば、読んだものから探す */
    private fun search(words: String) {
        if (words == state.value.words) return
        state.update { it.copy(words = words) }
        if (state.value.isStale) typing.change(isTyping = true) { tasks.reload { read() } }
    }

    private suspend fun read() {
        val words = state.value.words
        if (!isLarge) {
            val all = api.list(repository, word = "")
            isLarge = all.isCut
            if (!isLarge || words.isEmpty()) return show(all)
        }
        show(api.list(repository, words))
    }

    private fun show(list: BranchList) {
        state.update { it.copy(list = list) }
        details.reload()
    }

    /** 既定のブランチには、読む詳細が無い */
    private fun see(ids: List<String>) {
        val others =
            state.value.list
                ?.branches
                .orEmpty()
                .filterNot { it.isDefault }
                .map { it.id }
                .toSet()
        details.show(ids.filter { it in others })
    }

    private fun delete(branch: Branch) =
        tasks.change {
            api.delete(repository, branch)
            state.update { it.copy(list = it.list?.run { copy(branches = branches - branch) }) }
        }

    private fun create(name: String) {
        val list = state.value.list ?: return
        val source = state.value.draft?.source ?: return
        tasks.change {
            api.create(repository, list.repositoryId, name, source)
            state.update { it.copy(draft = null) }
            read()
        }
    }

    private companion object {
        /** 1 回に詳細を読むブランチの数 */
        const val DETAIL_CHUNK = 6
    }
}

/** 利用者の操作 */
sealed interface BranchesAction {
    data class Show(
        val view: BranchView,
    ) : BranchesAction

    data class Search(
        val words: String,
    ) : BranchesAction

    /** 画面に見えている行が変わった。[ids] は、ブランチではない行の key も含む */
    data class See(
        val ids: List<String>,
    ) : BranchesAction

    data class Delete(
        val branch: Branch,
    ) : BranchesAction
}

/** 新しいブランチを作る画面での操作 */
sealed interface NewBranchAction : BranchesAction {
    data object Open : NewBranchAction

    data object Close : NewBranchAction

    /** 元にするブランチの候補を探す */
    data class FindSources(
        val word: String,
    ) : NewBranchAction

    data class PickSource(
        val name: String,
    ) : NewBranchAction

    data class Create(
        val name: String,
    ) : NewBranchAction
}

/** 作ろうとしている新しいブランチ */
data class NewBranch(
    /** 元にするブランチの名前 */
    val source: String,
    val sources: Choices<NameChoice> = Choices(),
)

data class BranchesUiState(
    val view: BranchView,
    /** まだ読んでいなければ null */
    val list: BranchList? = null,
    /** 名前を絞る言葉 */
    val words: String = "",
    /** ブランチの ID ごとに持つ、見えた行の詳細 */
    val details: Map<String, BranchDetail> = emptyMap(),
    /** 新しいブランチを作る画面を閉じていれば null */
    val draft: NewBranch? = null,
    val progress: Progress = Progress(),
) {
    /** 見せている一覧に、[words] に合うものが欠けていて、読み直している */
    val isStale: Boolean get() = list != null && list.word != words && !list.covers(words)

    val isLoading: Boolean
        get() = progress.isLoading || progress.isChanging || ((list == null || isStale) && progress.error == null)

    fun shown(now: Instant): List<Branch> = list?.find(words, view, now).orEmpty()
}
