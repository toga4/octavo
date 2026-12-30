package dev.clomie.octavo.feature.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.checks.CauseReader
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.checks.toFailedCheck
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.Refreshable
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.reloadUntil
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RunViewModel(
    private val ref: RunRef,
    private val api: RunApi,
    private val actionsApi: ActionsApi,
    private val downloader: FileDownloader,
    checksApi: ChecksApi,
    private val settings: JsonFile<DisplaySettings>,
    initialAttempt: Int? = null,
) : ViewModel(),
    Refreshable {
    val state: StateFlow<RunUiState>
        field =
        MutableStateFlow(
            RunUiState(
                ref,
                initialAttempt,
                knownTitle = api.knownTitle(ref),
                showsGraph = settings.state.value.showsJobGraph,
                awaitsRows = true,
            ),
        )

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** 実行するコミットは回によらず同じなので、PR とワークフローのファイルは 1 回だけ読む */
    private val pull = SharedRead(viewModelScope) { api.pull(state.mapNotNull { it.run }.first()) }
    private val plan = SharedRead(viewModelScope) { api.plan(state.mapNotNull { it.run }.first()) }
    private val changedPaths =
        SharedRead(viewModelScope) {
            pull
                .get()
                ?.let { checksApi.changedPaths(ChecksSubject.Pull(it.ref)) }
                .orEmpty()
        }
    private val causes =
        CauseReader(
            tasks,
            read = { checksApi.cause(ref.repository, it, changedPaths::get) },
            onShow = { causes -> state.update { it.copy(causes = causes) } },
        )

    init {
        viewModelScope.launch {
            downloader.states.collect { downloads -> state.update { it.copy(downloads = downloads) } }
        }
        viewModelScope.launch {
            settings.state.collect { display -> state.update { it.copy(showsGraph = display.showsJobGraph) } }
        }
    }

    override val isChangingItself: Boolean
        get() = state.value.run { run?.state?.isActive == true && progress.error == null }

    override fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.run == null) { reload() }

    fun perform(action: RunAction) {
        when (action) {
            is RunAction.Show -> causes.show(action.job.toCheck())
            is RunAction.Retry -> causes.retry(action.job.toCheck())
            is RunAction.Select -> state.update { it.toggle(action.job) }
            is RunAction.ShowAttempt -> showAttempt(action.number)
            is RunAction.RerunFailed -> rerun { actionsApi.rerunFailedJobs(ref, action.withDebugLog) }
            is RunAction.RerunAll -> rerun { actionsApi.rerun(ref, action.withDebugLog) }
            is RunAction.RerunJob -> rerun { actionsApi.rerunJob(action.job.ref) }
            is RunAction.Cancel -> cancel(action.isForced)
            RunAction.Approve -> approve()
            is RunAction.Review -> review(action)
            is RunAction.Download -> tasks.runAlongside { downloader.download(action.file) }
            is RunAction.ShowGraph -> showGraph(action.isShown)
            is RunAction.CancelDownload -> downloader.cancel(action.file.key)
        }
    }

    /** [read] が失敗したら、見せているものを残す */
    private suspend fun <T> showIfReadable(
        read: suspend () -> T,
        show: RunUiState.(T) -> RunUiState,
    ) {
        try {
            val found = read()
            state.update { it.show(found) }
        } catch (_: GitHubException) {
            return
        }
    }

    private suspend fun reload() {
        val run = api.load(ref, state.value.attempt)
        state.update { it.show(run) }
        // PR・依存・注意は、読めなくても画面を使える
        tasks.readAlongside(onFailure = {}) {
            coroutineScope {
                launch { showIfReadable({ pull.get() }) { copy(pull = it) } }
                launch { showIfReadable({ plan.get() }) { copy(plan = it) } }
            }
            state.update { it.copy(awaitsRows = false) }
        }
        tasks.readAlongside(onFailure = {}) {
            val notices = api.notices(run.jobs)
            state.update { it.copy(notices = notices) }
        }
        tasks.readAlongside(onFailure = {}) {
            // GitHub は、最後の回の成果物だけを返す
            val artifacts = if (run.attempt == run.lastAttempt) api.artifacts(ref) else emptyList()
            state.update { it.copy(artifacts = artifacts) }
        }
        val gates = if (run.isWaiting) actionsApi.gates(ref) else emptyList()
        state.update { it.copy(gates = gates) }
    }

    private fun showGraph(isShown: Boolean) =
        tasks.runAlongside { settings.update { it.copy(showsJobGraph = isShown) } }

    private fun showAttempt(number: Int) {
        state.update { it.copy(attempt = number.takeIf { n -> n != it.run?.lastAttempt }) }
        tasks.reload(::reload)
    }

    /** [send] で動かし直し、新しい回が読めるまで待つ */
    private fun rerun(send: suspend () -> Unit) {
        val before = state.value.run?.lastAttempt ?: return
        tasks.change {
            send()
            state.update { it.copy(attempt = null) }
            reloadUntil({ state.value.run?.let { it.lastAttempt > before } == true }, ::reload)
        }
    }

    private fun cancel(isForced: Boolean) =
        tasks.change {
            if (isForced) actionsApi.forceCancel(ref) else actionsApi.cancel(ref)
            reloadUntil({ !isChangingItself }, ::reload)
        }

    private fun approve() =
        tasks.change {
            actionsApi.approve(ref)
            reloadUntil({ state.value.run?.awaitsApproval == false }, ::reload)
        }

    private fun review(action: RunAction.Review) =
        tasks.change {
            actionsApi.review(ref, action.environments, action.isApproved, action.comment)
            reloadUntil({ state.value.gates.none { it.environmentId in action.environments } }, ::reload)
        }
}

/** 利用者の操作と、画面に出た項目の通知 */
sealed interface RunAction {
    /** 失敗したジョブが画面に出た。原因を読む */
    data class Show(
        val job: Job,
    ) : RunAction

    /** 読めなかった原因を、もう一度読む */
    data class Retry(
        val job: Job,
    ) : RunAction

    /** コピーするジョブの印を付け外しする */
    data class Select(
        val job: Job,
    ) : RunAction

    /** [number] 回目の結果を見せる */
    data class ShowAttempt(
        val number: Int,
    ) : RunAction

    /** ジョブを、一覧か流れ図で見せる */
    data class ShowGraph(
        val isShown: Boolean,
    ) : RunAction

    data class RerunFailed(
        val withDebugLog: Boolean,
    ) : RunAction

    data class RerunAll(
        val withDebugLog: Boolean,
    ) : RunAction

    data class RerunJob(
        val job: Job,
    ) : RunAction

    data class Cancel(
        /** ジョブの後始末を待たない */
        val isForced: Boolean = false,
    ) : RunAction

    /** 承認を待っている実行を始める */
    data object Approve : RunAction

    /** 待っている [environments] への公開を承認するか、却下する */
    data class Review(
        val environments: Set<Long>,
        val isApproved: Boolean,
        val comment: String,
    ) : RunAction

    /** 成果物を端末に保存する */
    data class Download(
        val file: RemoteFile,
    ) : RunAction

    data class CancelDownload(
        val file: RemoteFile,
    ) : RunAction
}

data class RunUiState(
    val ref: RunRef,
    /** 見せる回。null なら最後の回 */
    val attempt: Int? = null,
    val run: Run? = null,
    /** PR とジョブの依存を、まだ初めて読んでいる。上に入る行を後から足さないように、ジョブを見せずに待つ */
    val awaitsRows: Boolean = false,
    val pull: RunPull? = null,
    /** ワークフローのファイルに書いた、ジョブの依存。読めないか、図にするものが無ければ null */
    val plan: JobPlan? = null,
    /** ジョブを流れ図で見せる。図を作れなければ、一覧で見せる */
    val showsGraph: Boolean = false,
    val notices: List<RunNotice> = emptyList(),
    /** 最後の回の成果物。前の回を見ているときは空 */
    val artifacts: List<Artifact> = emptyList(),
    /** 端末に保存しているファイルの状態。[RemoteFile.key] ごとに持つ */
    val downloads: Map<String, DownloadState> = emptyMap(),
    /** 承認か時間を待っている environment */
    val gates: List<Gate> = emptyList(),
    /** 失敗したジョブの原因。[dev.clomie.octavo.core.checks.Check.id] ごとに持つ */
    val causes: Map<String, CauseState> = emptyMap(),
    /** コピーすると印を付けた、失敗したジョブの番号 */
    val selected: Set<Long> = emptySet(),
    val progress: Progress = Progress(),
    /** 一覧などで読んだ題名。読んでいなければ null */
    private val knownTitle: String? = null,
) {
    /** まだ分からなければ null */
    val title: String? get() = run?.title ?: knownTitle

    /** まだ読んでいないため、一覧などで読んだ題名だけを見せる */
    internal val showsOnlyTitle: Boolean get() = run == null && knownTitle != null

    /** 見ている人が承認すると、[run] が始まる */
    val canApprove: Boolean get() = run?.awaitsApproval == true && pull?.canApprove == true

    fun causeOf(job: Job): CauseState? = causes[job.toCheck().id]

    /** コピーする、印を付けた失敗 */
    val handoff: Handoff
        get() =
            Handoff(
                notes = emptyList(),
                failures =
                    run?.failed.orEmpty().filter { it.ref.id in selected }.map { job ->
                        job.toCheck().toFailedCheck((causeOf(job) as? CauseState.Found)?.cause)
                    },
            )

    internal fun toggle(job: Job): RunUiState {
        val id = job.ref.id
        return copy(selected = if (id in selected) selected - id else selected + id)
    }

    /** もう失敗していないジョブは、コピーする印を外す */
    internal fun show(run: Run) = copy(run = run, selected = selected.intersect(run.failed.map { it.ref.id }.toSet()))
}
