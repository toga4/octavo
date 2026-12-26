package dev.clomie.octavo.feature.runs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.Refreshable
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Instant

class RunsViewModel(
    repository: RepositoryRef,
    api: RunsApi,
    private val actionsApi: ActionsApi,
    /** 初めに絞る条件 */
    query: RunQuery = RunQuery(),
) : ViewModel(),
    Refreshable {
    private val mutableState = MutableStateFlow(RunsUiState(RunFilter.of(query)))
    val state: StateFlow<RunsUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val reader =
        PagedReader(
            tasks,
            key = { it.ref.id },
            load = { page -> api.page(repository, state.value.filter, page) },
            shown = { state.value.runs },
            onShow = ::show,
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
            search = { word -> recent(word) { it.branch?.let(::NameChoice) } + api.branches(repository, word) },
            onShow = { found -> mutableState.update { it.copy(branches = found.distinct()) } },
        )

    // GitHub の検索は、bot を返さない
    private val actors =
        ChoiceFinder(
            viewModelScope,
            search = { word -> api.people(repository, word) + recent(word) { ActorChoice(it.actor) } },
            onShow = { found -> mutableState.update { it.copy(actors = found.distinct()) } },
        )

    /** 待っている environment を読んだときの、実行が止まった時刻。実行の番号ごとに持つ */
    private val gatesReadAt = mutableMapOf<Long, Instant?>()

    override val isChangingItself: Boolean
        get() = state.value.run { runs?.items?.any { it.state.isActive } == true && progress.error == null }

    override fun refresh(byUser: Boolean) {
        nameWorkflow()
        tasks.load(isShown = byUser) { reader.reload() }
    }

    /** リンクから開いたワークフローの名前を読む。一覧はファイルの名前で読めるため、待たせない */
    private fun nameWorkflow() {
        val linked = state.value.filter.workflow
        if (linked == null || linked.id != null) return
        // 読めなければ、ファイルの名前のまま見せ、次に一覧を読むときに読み直す
        tasks.readAlongside(onFailure = {}) {
            val named = allWorkflows.get().firstOrNull { it.key == linked.key } ?: return@readAlongside
            mutableState.update { now ->
                if (now.filter.workflow == linked) now.copy(filter = now.filter.copy(workflow = named)) else now
            }
        }
    }

    fun perform(action: RunsAction) {
        when (action) {
            is RunsAction.Filter -> filter(action.filter)
            is RunsAction.FindWorkflows -> workflows.find(action.word)
            is RunsAction.FindBranches -> branches.find(action.word)
            is RunsAction.FindActors -> actors.find(action.word)
            RunsAction.ReadMore -> reader.readMore()
        }
    }

    private fun show(runs: PagedList<RunItem>?) {
        mutableState.update { it.copy(runs = runs) }
        for (run in runs?.items.orEmpty()) {
            // 実行ごとに読むため、待つものが変わったときだけ読み直す
            if (run.state != RunState.Waiting || gatesReadAt[run.ref.id] == run.stoppedAt) continue
            gatesReadAt[run.ref.id] = run.stoppedAt
            tasks.readAlongside(onFailure = { gatesReadAt -= run.ref.id }) {
                val gates = actionsApi.gates(run.ref)
                mutableState.update { it.copy(gates = it.gates + (run.ref.id to gates)) }
            }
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
    /** 承認待ちの実行が待っている environment。実行の番号ごとに持つ */
    val gates: Map<Long, List<Gate>> = emptyMap(),
    val workflows: Choices<Workflow> = Choices(),
    val branches: Choices<NameChoice> = Choices(),
    val actors: Choices<ActorChoice> = Choices(),
    val progress: Progress = Progress(),
) {
    val isLoading: Boolean get() = progress.isLoading || (runs == null && progress.error == null)
}
