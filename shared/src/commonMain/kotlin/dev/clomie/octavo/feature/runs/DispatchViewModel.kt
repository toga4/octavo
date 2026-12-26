package dev.clomie.octavo.feature.runs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** ワークフローの手動実行。閉じても、入力した値は、リポジトリの画面を開いている間は残る */
class DispatchViewModel(
    private val repository: RepositoryRef,
    private val api: DispatchApi,
    runsApi: RunsApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DispatchUiState(repository))
    val state: StateFlow<DispatchUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val branches =
        ChoiceFinder(
            viewModelScope,
            search = { word -> runsApi.branches(repository, word) },
            onShow = { found -> mutableState.update { it.copy(branches = found) } },
        )
    private val registered = SharedRead(viewModelScope) { runsApi.workflows(repository) }
    private val allEnvironments = SharedRead(viewModelScope) { api.environments(repository) }
    private val environments =
        ChoiceFinder(
            viewModelScope,
            search = { word -> allEnvironments.get().filter { it.matches(word) } },
            onShow = { found -> mutableState.update { it.copy(environments = found) } },
        )

    fun perform(action: DispatchAction) {
        when (action) {
            is DispatchAction.Open -> open(action.file)
            is DispatchAction.PickWorkflow -> mutableState.update { it.copy(file = action.workflow.file) }
            is DispatchAction.PickBranch -> pickBranch(action.name)
            is DispatchAction.FindBranches -> branches.find(action.word)
            is DispatchAction.FindEnvironments -> environments.find(action.word)
            is DispatchAction.Write -> mutableState.update { it.write(action.input, action.value) }
            DispatchAction.Start -> start()
            DispatchAction.Opened -> mutableState.update { it.copy(started = null) }
        }
    }

    private fun open(file: String?) {
        if (file != null) mutableState.update { it.copy(file = file) }
        tasks.load(isShown = state.value.workflows == null) { read(state.value.branch) }
    }

    /** 入力欄は、選んだブランチのファイルが決める */
    private fun pickBranch(name: String) {
        if (name == state.value.branch) return
        mutableState.update { it.copy(branch = name, workflows = null) }
        tasks.reload { read(name) }
    }

    private suspend fun read(branch: String?) {
        val (loaded, active) =
            coroutineScope {
                val files = async { api.workflows(repository, branch) }
                // 止めているワークフローと、GitHub がまだ登録していないワークフローは、GitHub が断る
                val active = registered.get().filter { it.isActive }.map { it.file }
                files.await() to active.toSet()
            }
        mutableState.update {
            it.copy(branch = loaded.branch, workflows = loaded.items.filter { workflow -> workflow.file in active })
        }
    }

    private fun start() {
        val now = state.value
        val workflow = now.workflow ?: return
        val branch = now.branch ?: return
        tasks.change {
            val run = api.start(repository, workflow, branch, workflow.inputs.associate { it.name to now.valueOf(it) })
            mutableState.update { it.copy(started = Started(run)) }
        }
    }
}

/** 利用者の操作 */
sealed interface DispatchAction {
    /** 入力する画面を開いた。[file] は、初めに選ぶワークフローのファイルの名前 */
    data class Open(
        val file: String?,
    ) : DispatchAction

    data class PickWorkflow(
        val workflow: ManualWorkflow,
    ) : DispatchAction

    data class PickBranch(
        val name: String,
    ) : DispatchAction

    data class FindBranches(
        val word: String,
    ) : DispatchAction

    data class FindEnvironments(
        val word: String,
    ) : DispatchAction

    /** [input] の欄の値を変えた */
    data class Write(
        val input: WorkflowInput,
        val value: String,
    ) : DispatchAction

    data object Start : DispatchAction

    /** 始めた実行の画面へ移った */
    data object Opened : DispatchAction
}

/** 始めた実行 */
data class Started(
    /** GitHub が実行の番号を返さなければ null */
    val run: RunRef?,
)

data class DispatchUiState(
    val repository: RepositoryRef,
    /** 実行するブランチ。既定のブランチの名前を読むまでは null */
    val branch: String? = null,
    /** [branch] で、今、手動で実行できるワークフロー。まだ読んでいなければ null */
    val workflows: List<ManualWorkflow>? = null,
    /** 選んだワークフローのファイルの名前 */
    private val file: String? = null,
    /** 利用者が変えた値。ワークフローのファイルと、入力欄の名前ごとに持つ */
    private val written: Map<Pair<String, String>, String> = emptyMap(),
    val branches: Choices<NameChoice> = Choices(),
    val environments: Choices<NameChoice> = Choices(),
    val started: Started? = null,
    val progress: Progress = Progress(),
) {
    val workflow: ManualWorkflow? get() = workflows?.run { firstOrNull { it.file == file } ?: firstOrNull() }

    fun valueOf(input: WorkflowInput): String = written[keyOf(input)] ?: input.initial

    /** 必須の欄がすべて埋まっていて、実行できる */
    val canStart: Boolean
        get() = !progress.isChanging && branch != null && workflow?.inputs?.none(::isMissing) == true

    /** 必須なのに、値が無い。空の欄には、GitHub が既定の値を使う */
    fun isMissing(input: WorkflowInput): Boolean =
        input.isRequired && input.default.isEmpty() && valueOf(input).isBlank()

    val isLoading: Boolean get() = workflows == null && progress.error == null

    internal fun write(
        input: WorkflowInput,
        value: String,
    ) = copy(written = written + (keyOf(input) to value))

    private fun keyOf(input: WorkflowInput) = workflow?.file.orEmpty() to input.name
}
