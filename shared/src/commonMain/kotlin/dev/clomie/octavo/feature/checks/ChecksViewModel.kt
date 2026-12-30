package dev.clomie.octavo.feature.checks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.checks.CauseReader
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.Checks
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.checks.HeldRuns
import dev.clomie.octavo.core.checks.toFailedCheck
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.sortedByPlace
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.Refreshable
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.reloadUntil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration

class ChecksViewModel(
    private val subject: ChecksSubject,
    private val api: ChecksApi,
    private val actionsApi: ActionsApi,
    private val notes: JsonFile<Notes>,
) : ViewModel(),
    Refreshable {
    val state: StateFlow<ChecksUiState>
        field = MutableStateFlow(ChecksUiState(subject))

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** 変更したファイル。複数の原因が同じ答えを使う */
    private val changedPaths = SharedRead(viewModelScope) { api.changedPaths(subject) }
    private val causes =
        CauseReader(
            tasks,
            read = { api.cause(subject.repository, it, changedPaths::get) },
            onShow = { causes -> state.update { it.copy(causes = causes) } },
        )
    private var isReadingDurations = false

    override val isChangingItself: Boolean get() = state.value.run { hasRunning && progress.error == null }

    init {
        if (subject is ChecksSubject.Pull) {
            viewModelScope.launch {
                notes.state.collect { saved -> state.update { it.copy(notes = saved.of(subject.ref)) } }
            }
        }
    }

    override fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.checks == null) { reload() }

    fun perform(action: ChecksAction) {
        when (action) {
            is ChecksAction.Show -> {
                causes.show(action.check)
            }

            is ChecksAction.Retry -> {
                causes.retry(action.check)
            }

            is ChecksAction.Select -> {
                state.update { it.select(it.selected.toggled(action.id)) }
            }

            is ChecksAction.Hand -> {
                state.update { it.copy(handedNotes = action.noteIds) }
                tasks.runAlongside { notes.update { it.hand(action.noteIds) } }
            }

            is ChecksAction.Rerun -> {
                rerun(action.check)
            }

            is ChecksAction.RerunFailed -> {
                startEach(state.value.checks?.rerunnableFailedRuns) {
                    actionsApi.rerunFailedJobs(it, action.withDebugLog)
                }
            }

            is ChecksAction.RerunAll -> {
                startEach(state.value.checks?.rerunnableRuns) { actionsApi.rerun(it, action.withDebugLog) }
            }

            ChecksAction.Approve -> {
                startEach(
                    state.value.held.runs
                        .map { it.id },
                    actionsApi::approve,
                )
            }
        }
    }

    private suspend fun reload() {
        val (isMine, checks, held) = api.load(subject)
        val unsuccessful = checks.unsuccessful.map { it.id }
        state.update {
            it.copy(isMine = isMine, checks = checks, held = held).select(it.selected.intersect(unsuccessful.toSet()))
        }
        if (checks.running.isNotEmpty()) readDurations()
    }

    /** 実行中のチェックの進み具合を見積もるために、前に動いたときの所要時間を 1 回だけ読む */
    private fun readDurations() {
        if (isReadingDurations) return
        isReadingDurations = true
        tasks.readAlongside(onFailure = {}) {
            val durations = api.previousDurations(subject)
            state.update { it.copy(previousDurations = durations) }
        }
    }

    private fun rerun(check: Check) {
        val job = check.source as? CheckSource.ActionsJob ?: return
        tasks.change {
            actionsApi.rerunJob(job.refIn(subject.repository))
            reloadUntil({ state.value.hasRunning }, ::reload)
        }
    }

    /** [runs] のワークフローの実行を、1 つずつ [send] で動かす */
    private fun startEach(
        runs: List<Long>?,
        send: suspend (RunRef) -> Unit,
    ) {
        if (runs.isNullOrEmpty()) return
        tasks.change {
            runs.forEach { send(RunRef(subject.repository, it)) }
            reloadUntil({ state.value.run { hasRunning && held.runs.none { it.id in runs } } }, ::reload)
        }
    }
}

private fun Set<String>.toggled(id: String) = if (id in this) this - id else this + id

/** 利用者の操作と、画面に出た項目の通知 */
sealed interface ChecksAction {
    /** 失敗したチェックが画面に出た。原因を読む */
    data class Show(
        val check: Check,
    ) : ChecksAction

    /** 原因を読めなかったチェックの原因を、読み直す */
    data class Retry(
        val check: Check,
    ) : ChecksAction

    /** コピーするチェックの印を付け外しする */
    data class Select(
        val id: String,
    ) : ChecksAction

    data class Rerun(
        val check: Check,
    ) : ChecksAction

    /** 失敗したジョブだけを、すべてのワークフローの実行で動かし直す */
    data class RerunFailed(
        /** GitHub が細かいログも書く */
        val withDebugLog: Boolean = false,
    ) : ChecksAction

    /** すべてのワークフローの実行の、すべてのジョブを動かし直す */
    data class RerunAll(
        /** GitHub が細かいログも書く */
        val withDebugLog: Boolean = false,
    ) : ChecksAction

    /** 承認を待っているワークフローの実行を、すべて始める */
    data object Approve : ChecksAction

    /** 失敗と一緒にコピーしたコメントに、コピーした印を付ける */
    data class Hand(
        val noteIds: Set<Int>,
    ) : ChecksAction
}

data class ChecksUiState(
    val subject: ChecksSubject,
    val checks: Checks? = null,
    val held: HeldRuns = HeldRuns(),
    /** 失敗したチェックの [Check.id] ごとの原因 */
    val causes: Map<String, CauseState> = emptyMap(),
    /** 前に動いたときに、チェックごとにかかった時間 */
    val previousDurations: Map<Pair<String?, String>, Duration> = emptyMap(),
    /** コピーすると印を付けた、失敗したチェックの [Check.id] */
    val selected: Set<String> = emptySet(),
    val progress: Progress = Progress(),
    /** 自分が作った PR か。ほかの人の PR のコメントは、レビューで送る */
    val isMine: Boolean = false,
    /** PR に書いた、自分のコメント */
    val notes: List<Note> = emptyList(),
    /** この画面でコピーしたコメントの [Note.id] */
    val handedNotes: Set<Int> = emptySet(),
) {
    val hasRunning: Boolean get() = checks?.running?.isNotEmpty() == true

    /**
     * 実行中の [check] が前に成功したときにかかった時間。分からなければ null。
     *
     * 同じコミットでやり直す前の結果と、ベースブランチか親のコミットの結果のどちらも、成功したものだけを使う。
     * 途中で失敗した結果の所要時間は、短すぎるため。
     */
    fun previousDurationOf(check: Check): Duration? =
        checks
            ?.superseded
            ?.firstOrNull { it.key == check.key && it.result == CheckNode.Result.Passed && it.duration != null }
            ?.duration
            ?: previousDurations[check.key]

    /** 印を付けるチェックを [ids] に変える。変えたら、もうコピーしたコメントを、一緒にコピーし直さない */
    fun select(ids: Set<String>) = copy(selected = ids, handedNotes = if (ids == selected) handedNotes else emptySet())

    /** コピーする、印を付けた失敗とコメント。コピーした後も、数が変わらないように、コピーしたコメントを残す */
    val handoff: Handoff
        get() =
            Handoff(
                notes =
                    if (isMine) {
                        notes.unhanded().ifEmpty { notes.filter { it.id in handedNotes } }.sortedByPlace()
                    } else {
                        emptyList()
                    },
                failures =
                    checks?.unsuccessful.orEmpty().filter { it.id in selected }.map { check ->
                        check.toFailedCheck((causes[check.id] as? CauseState.Found)?.cause)
                    },
            )
}
