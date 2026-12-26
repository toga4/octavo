package dev.clomie.octavo.feature.job

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.Refreshable
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.reloadUntil
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job as Task

class JobViewModel(
    private val ref: JobRef,
    private val api: JobApi,
    private val actionsApi: ActionsApi,
    private val settings: JsonFile<DisplaySettings>,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel(),
    Refreshable {
    private val mutableState = MutableStateFlow(JobUiState(ref, lineDisplay = settings.state.value.logDisplay))
    val state: StateFlow<JobUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private var searching: Task? = null

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(lineDisplay = display.logDisplay) } }
        }
    }

    override val isChangingItself: Boolean
        get() = state.value.run { page?.isRunActive == true && progress.error == null }

    override fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.page == null) { reload() }

    fun perform(action: JobAction) {
        when (action) {
            is JobAction.ToggleStep -> mutableState.update { it.toggleStep(action.number) }
            is JobAction.ToggleGroup -> mutableState.update { it.toggleGroup(action.heading) }
            is JobAction.Move -> mutableState.update { it.move(action.distance) }
            is JobAction.Search -> search(action.word)
            is JobAction.SelectLineDisplay -> selectLineDisplay(action.lineDisplay)
            JobAction.CloseSearch -> closeSearch()
            JobAction.Rerun -> rerun()
            JobAction.RunOpened -> mutableState.update { it.copy(isRerun = false) }
        }
    }

    private suspend fun reload() {
        val page = api.load(ref)
        mutableState.update { it.show(page) }
        // 終わったジョブのログは変わらない
        if (page.job.state.isActive || state.value.log is LogState.Found) return
        val log = api.log(page.job)
        mutableState.update { it.show(log) }
    }

    private fun search(word: String) {
        searching?.cancel()
        mutableState.update { it.copy(search = LogSearch(word)) }
        val log = (state.value.log as? LogState.Found)?.log ?: return
        searching =
            viewModelScope.launch {
                val hits = withContext(computation) { log.search(word) }
                mutableState.update { it.copy(search = LogSearch(word, hits), marked = -1).move(1) }
            }
    }

    private fun selectLineDisplay(lineDisplay: LineDisplay) =
        tasks.runAlongside { settings.update { it.copy(logDisplay = lineDisplay) } }

    private fun closeSearch() {
        searching?.cancel()
        mutableState.update { it.copy(search = null, marked = -1) }
    }

    /** 動かし直し、新しい回が読めるようになるまで待つ */
    private fun rerun() {
        val before = state.value.page?.lastAttempt ?: return
        tasks.change {
            actionsApi.rerunJob(ref)
            reloadUntil({ state.value.page?.let { it.lastAttempt > before } == true }) {
                val page = api.load(ref)
                mutableState.update { it.show(page) }
            }
            mutableState.update { it.copy(isRerun = true) }
        }
    }
}

/** 利用者の操作 */
sealed interface JobAction {
    /** ステップのログを開くか閉じる */
    data class ToggleStep(
        val number: Int,
    ) : JobAction

    /** ログの中の、折りたたむまとまりを開くか閉じる */
    data class ToggleGroup(
        val heading: LogPosition,
    ) : JobAction

    /** エラーか、探した言葉のある行へ移る。1 なら次、-1 なら前 */
    data class Move(
        val distance: Int,
    ) : JobAction

    /** ログの中を探す */
    data class Search(
        val word: String,
    ) : JobAction

    data object CloseSearch : JobAction

    /** 長い行を、折り返すか横に送る */
    data class SelectLineDisplay(
        val lineDisplay: LineDisplay,
    ) : JobAction

    data object Rerun : JobAction

    /** 動かし直した後の、新しい結果のある実行の画面を開いた */
    data object RunOpened : JobAction
}

/** ログの読み込み状況 */
sealed interface LogState {
    data object Loading : LogState

    class Found(
        val log: JobLog,
    ) : LogState

    /** ジョブが動いている間は、GitHub がログを返さない */
    data object Unfinished : LogState

    /** 期限が切れたか、ジョブがログを書かなかった */
    data object Missing : LogState
}

/** ログの中で探している言葉と、それを含む行 */
data class LogSearch(
    val word: String,
    val hits: List<LogPosition> = emptyList(),
)

/** 見せる行。同じ行へ続けて移っても画面が動くように、移るたびに [serial] を変える */
data class LogTarget(
    val position: LogPosition,
    val serial: Int,
)

data class JobUiState(
    val ref: JobRef,
    val page: JobPage? = null,
    val log: LogState = LogState.Loading,
    val lineDisplay: LineDisplay = LineDisplay.Wrap,
    val openSteps: Set<Int> = emptySet(),
    /** 開いているまとまりの見出し */
    val openGroups: Set<LogPosition> = emptySet(),
    val search: LogSearch? = null,
    /** [marks] のうち、最後に移った行の番号。まだ移っていなければ -1 */
    val marked: Int = -1,
    val target: LogTarget? = null,
    /** 動かし直した。新しい結果は別のジョブになるため、実行の画面を開く */
    val isRerun: Boolean = false,
    val progress: Progress = Progress(),
) {
    /** 順に移れる行。探している間は見つけた行、そうでなければエラーの行 */
    val marks: List<LogPosition>
        get() = search?.hits ?: (log as? LogState.Found)?.log?.errors.orEmpty()

    internal fun toggleStep(number: Int) =
        copy(openSteps = if (number in openSteps) openSteps - number else openSteps + number)

    internal fun toggleGroup(heading: LogPosition) =
        copy(openGroups = if (heading in openGroups) openGroups - heading else openGroups + heading)

    /** 初めて読んだときは、動いているステップを開く */
    internal fun show(page: JobPage): JobUiState {
        val isActive = page.job.state.isActive
        val opened = if (this.page == null) setOfNotNull(page.job.currentStep?.number) else openSteps
        return copy(page = page, log = if (isActive) LogState.Unfinished else log.orLoading(), openSteps = opened)
    }

    private fun LogState.orLoading() = if (this == LogState.Unfinished) LogState.Loading else this

    /** ログを読み終えたら、最初のエラーを見せる */
    internal fun show(log: JobLog?): JobUiState {
        if (log == null) return copy(log = LogState.Missing)
        val failed =
            page
                ?.job
                ?.steps
                .orEmpty()
                .filter { it.state == RunState.Failed }
                .map(Step::number)
        val whole = if (log.isWhole) setOf(JobLog.WHOLE) else emptySet()
        return copy(log = LogState.Found(log), openSteps = openSteps + failed + whole).move(1)
    }

    /** [distance] だけ先の行へ移る。最後の次は、最初に戻る。閉じているステップとまとまりは開く */
    internal fun move(distance: Int): JobUiState {
        val all = marks
        if (all.isEmpty()) return this
        val next = if (marked < 0 && distance < 0) all.lastIndex else (marked + distance).mod(all.size)
        val position = all[next]
        val group =
            (log as? LogState.Found)
                ?.log
                ?.of(position.step)
                ?.get(position.index)
                ?.group
        return copy(
            marked = next,
            openSteps = openSteps + position.step,
            openGroups = if (group == null) openGroups else openGroups + LogPosition(position.step, group),
            target = LogTarget(position, serial = (target?.serial ?: 0) + 1),
        )
    }
}
