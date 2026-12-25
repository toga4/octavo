package dev.clomie.octavo.feature.checks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.checks.Cause
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.Checks
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ChecksViewModel(
    private val ref: PullRequestRef,
    private val api: ChecksApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ChecksUiState(ref))
    val state: StateFlow<ChecksUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private var changedPaths: Deferred<List<String>>? = null
    private var isReadingDurations = false

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.checks == null) { reload() }

    fun perform(action: ChecksAction) {
        when (action) {
            is ChecksAction.Show -> {
                readCause(action.check)
            }

            is ChecksAction.Retry -> {
                mutableState.update { it.copy(causes = it.causes - action.check.id) }
                readCause(action.check)
            }

            is ChecksAction.Select -> {
                mutableState.update { it.copy(selected = it.selected.toggled(action.id)) }
            }

            is ChecksAction.Rerun -> {
                rerun(action.check)
            }

            ChecksAction.RerunFailed -> {
                rerunFailed()
            }
        }
    }

    /**
     * 実行中のチェックがある間、一定の間隔で読み直し続ける。
     *
     * 画面が見えている間だけ呼ぶ。止めるときは、呼び出した側がやめる。
     */
    suspend fun keepRefreshing() {
        while (true) {
            delay(REFRESH_INTERVAL)
            val current = state.value
            // 失敗しているときは、利用者が読み直すまで GitHub に問い合わせ続けない
            if (current.hasRunning && current.progress.error == null) refresh(byUser = false)
        }
    }

    private suspend fun reload() {
        val checks = api.load(ref)
        mutableState.update {
            it
                .copy(
                    checks = checks,
                    selected =
                        it.selected.filterTo(mutableSetOf()) { id ->
                            checks.failed.any { check -> check.id == id }
                        },
                )
        }
        if (checks.running.isNotEmpty()) readDurations()
    }

    /** 実行中のチェックの進み具合を見積もるために、ベースブランチのチェックの所要時間を 1 回だけ読む */
    private fun readDurations() {
        if (isReadingDurations) return
        isReadingDurations = true
        tasks.readAlongside(onFailure = {}) {
            val durations = api.previousDurations(ref)
            mutableState.update { it.copy(previousDurations = durations) }
        }
    }

    private fun readCause(check: Check) {
        if (check.id in state.value.causes) return
        setCause(check, CauseState.Loading)
        tasks
            .readAlongside(
                onFailure = { setCause(check, if (it.isTemporary) CauseState.Retry else CauseState.Missing) },
            ) {
                val cause = api.cause(ref, check, ::changed)
                setCause(check, cause?.let(CauseState::Found) ?: CauseState.Missing)
            }
    }

    private fun setCause(
        check: Check,
        cause: CauseState,
    ) = mutableState.update { it.copy(causes = it.causes + (check.id to cause)) }

    /** PR が変更したファイル。複数の原因が同じ答えを使うため、1 回だけ読む */
    private suspend fun changed(): List<String> {
        val reading = changedPaths ?: viewModelScope.async { api.changedPaths(ref) }.also { changedPaths = it }
        try {
            return reading.await()
        } catch (e: GitHubException) {
            // 読めなかったときは、次の原因が読み直す
            if (changedPaths === reading) changedPaths = null
            throw e
        }
    }

    private fun rerun(check: Check) {
        val job = check.source as? CheckSource.ActionsJob ?: return
        tasks.change {
            api.rerun(ref, job)
            reloadAfterRerun()
        }
    }

    private fun rerunFailed() {
        val runs =
            state.value.checks
                ?.rerunnableRuns
                .orEmpty()
        if (runs.isEmpty()) return
        tasks.change {
            api.rerunFailed(ref, runs)
            reloadAfterRerun()
        }
    }

    /** GitHub が再実行を受け付けてから、チェックの一覧に反映するまでには、少し間がある。実行中のチェックが現れるまで、数回読み直す */
    private suspend fun reloadAfterRerun() {
        repeat(RERUN_ATTEMPTS) {
            delay(RERUN_SETTLE)
            reload()
            if (state.value.hasRunning) return
        }
    }

    private companion object {
        val REFRESH_INTERVAL = 20.seconds
        val RERUN_SETTLE = 2.seconds
        const val RERUN_ATTEMPTS = 3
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

    /** Claude に渡すチェックの印を付け外しする */
    data class Select(
        val id: String,
    ) : ChecksAction

    data class Rerun(
        val check: Check,
    ) : ChecksAction

    data object RerunFailed : ChecksAction
}

/** 失敗したチェックの原因の読み込み状況 */
sealed interface CauseState {
    data object Loading : CauseState

    data class Found(
        val cause: Cause,
    ) : CauseState

    /** 原因が見つからない・読めない。ログを開くボタンだけを見せる */
    data object Missing : CauseState

    /** 通信に失敗した。読み直せる */
    data object Retry : CauseState
}

data class ChecksUiState(
    val ref: PullRequestRef,
    val checks: Checks? = null,
    /** 失敗したチェックの [Check.id] ごとの原因 */
    val causes: Map<String, CauseState> = emptyMap(),
    /** ベースブランチのチェックにかかった時間 */
    val previousDurations: Map<Pair<String?, String>, Duration> = emptyMap(),
    /** Claude に渡すと印を付けた、失敗したチェックの [Check.id] */
    val selected: Set<String> = emptySet(),
    val progress: Progress = Progress(),
) {
    val hasRunning: Boolean get() = checks?.running?.isNotEmpty() == true

    /**
     * 実行中の [check] が前に成功したときにかかった時間。分からなければ null。
     *
     * 同じコミットでやり直す前の結果と、ベースブランチの結果のどちらも、成功したものだけを使う。
     * 途中で失敗した結果の所要時間は、短すぎるため。
     */
    fun previousDurationOf(check: Check): Duration? =
        checks
            ?.superseded
            ?.firstOrNull { it.key == check.key && it.result == CheckNode.Result.Passed && it.duration != null }
            ?.duration
            ?: previousDurations[check.key]

    /** Claude に渡す、印を付けた失敗 */
    val failuresToHand: List<FailedCheck>
        get() =
            checks?.failed.orEmpty().filter { it.id in selected }.map { check ->
                val cause = (causes[check.id] as? CauseState.Found)?.cause
                FailedCheck(
                    name = check.name,
                    workflow = check.workflow,
                    excerpt = cause?.lines.orEmpty(),
                    path = cause?.place?.path,
                    line = cause?.place?.line,
                    url = check.url,
                )
            }
}
