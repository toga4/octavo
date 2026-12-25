package dev.clomie.octavo.feature.runs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.Refreshable
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RunsViewModel(
    repository: RepositoryRef,
    api: RunsApi,
) : ViewModel(),
    Refreshable {
    private val mutableState = MutableStateFlow(RunsUiState())
    val state: StateFlow<RunsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val reader =
        PagedReader(
            tasks,
            key = { it.ref.id },
            load = { page -> api.page(repository, state.value.filter, page) },
            onShow = { runs -> mutableState.update { it.copy(runs = runs) } },
        )
    private val allWorkflows = SharedRead(viewModelScope) { api.workflows(repository) }
    private val workflows =
        ChoiceFinder(
            viewModelScope,
            search = { word -> allWorkflows.get().filter { it.matches(word) } },
            onShow = { found -> mutableState.update { it.copy(workflows = found) } },
        )
    private val branches =
        ChoiceFinder(
            viewModelScope,
            search = { word -> recent(word) { it.branch?.let(::BranchChoice) } + api.branches(repository, word) },
            onShow = { found -> mutableState.update { it.copy(branches = found.distinct()) } },
        )

    // GitHub の検索は、bot を返さない
    private val actors =
        ChoiceFinder(
            viewModelScope,
            search = { word -> api.people(repository, word) + recent(word) { ActorChoice(it.actor) } },
            onShow = { found -> mutableState.update { it.copy(actors = found.distinct()) } },
        )

    override val isChangingItself: Boolean
        get() = state.value.run { runs?.items?.any { it.state.isActive } == true && progress.error == null }

    override fun refresh(byUser: Boolean) = tasks.load(isShown = byUser) { reader.reload() }

    fun perform(action: RunsAction) {
        when (action) {
            is RunsAction.Filter -> filter(action.filter)
            is RunsAction.FindWorkflows -> workflows.find(action.word)
            is RunsAction.FindBranches -> branches.find(action.word)
            is RunsAction.FindActors -> actors.find(action.word)
            RunsAction.ReadMore -> reader.readMore()
        }
    }

    private fun filter(filter: RunFilter) {
        if (filter == state.value.filter) return
        mutableState.update { it.copy(filter = filter) }
        reader.clear()
        tasks.reload(reader::reload)
    }

    /** 読んだ実行から [choice] で取り出した候補のうち、[word] に合うもの */
    private fun <T : Choice> recent(
        word: String,
        choice: (RunItem) -> T?,
    ): List<T> =
        state.value.runs
            ?.items
            .orEmpty()
            .mapNotNull(choice)
            .filter { it.matches(word) }

    private fun <T : Choice> Choices<T>.distinct() = copy(items = items.distinctBy { it.key })
}

/** 利用者の操作 */
sealed interface RunsAction {
    data class Filter(
        val filter: RunFilter,
    ) : RunsAction

    /** 絞り込みに使うワークフローの候補を探す */
    data class FindWorkflows(
        val word: String,
    ) : RunsAction

    /** 絞り込みに使うブランチの候補を探す */
    data class FindBranches(
        val word: String,
    ) : RunsAction

    /** 絞り込みに使う人の候補を探す */
    data class FindActors(
        val word: String,
    ) : RunsAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : RunsAction
}

data class RunsUiState(
    val filter: RunFilter = RunFilter(),
    /** まだ読んでいないか、絞り込みを変えて読み直していれば null */
    val runs: PagedList<RunItem>? = null,
    val workflows: Choices<Workflow> = Choices(),
    val branches: Choices<BranchChoice> = Choices(),
    val actors: Choices<ActorChoice> = Choices(),
    val progress: Progress = Progress(),
) {
    val isLoading: Boolean get() = progress.isLoading || (runs == null && progress.error == null)
}
