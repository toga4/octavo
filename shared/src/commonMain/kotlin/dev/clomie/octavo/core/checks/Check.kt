package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.code.lineText
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckResults
import dev.clomie.octavo.core.github.HeldRun
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.notes.FailedCheck
import kotlin.time.Duration
import kotlin.time.Instant

/** CI のチェック 1 つ */
data class Check(
    /** 画面の中で、チェックを見分ける印。やり直すと別の値になる */
    val id: String,
    val name: String,
    val workflow: String?,
    val result: CheckNode.Result,
    /** マージに必須のチェック */
    val isRequired: Boolean,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val source: CheckSource,
    /** GitHub の画面でログを開く URL */
    val url: String?,
    /** コミットのステータスの説明 */
    val description: String?,
) {
    /** 同じ名前のチェックを、やり直した結果や別のコミットの結果と結び付ける印 */
    val key: Pair<String?, String> get() = workflow to name

    /** ログなどを見せる画面がある */
    val hasPage: Boolean get() = source is CheckSource.ActionsJob || url != null

    /** 終わったチェックの所要時間。始まりが終わりより後に記録された、実行しなかったチェックでは 0 */
    val duration: Duration?
        get() {
            if (startedAt == null || completedAt == null) return null
            return (completedAt - startedAt).coerceAtLeast(Duration.ZERO)
        }
}

/** チェックが動いた場所。再実行とログの読み方は、場所で決まる */
sealed interface CheckSource {
    /** GitHub Actions のジョブ */
    data class ActionsJob(
        val jobId: Long,
        /** ジョブを含むワークフローの実行 */
        val runId: Long,
    ) : CheckSource {
        fun refIn(repository: RepositoryRef) = JobRef(RunRef(repository, runId), jobId)
    }

    /** Actions 以外のアプリのチェック */
    data class CheckRun(
        val id: Long,
    ) : CheckSource

    /** コミットのステータス */
    data object Status : CheckSource
}

/** [ChecksSubject] のチェック */
data class SubjectChecks(
    /** 自分が作った PR か。コミットでは false */
    val isMine: Boolean,
    val checks: Checks,
    val held: HeldRuns = HeldRuns(),
)

/** 承認を待っている、ワークフローの実行 */
data class HeldRuns(
    val runs: List<HeldRun> = emptyList(),
    /** 見ている人が承認できる */
    val canApprove: Boolean = false,
)

/** 1 つのコミットのチェックを、結果ごとに分けたもの。数え方は [CheckResults] に従う */
data class Checks(
    val sha: String?,
    val failed: List<Check>,
    val running: List<Check>,
    val passed: List<Check>,
    val skipped: List<Check>,
    val cancelled: List<Check>,
    /** やり直す前の結果 */
    val superseded: List<Check>,
) {
    /** ジョブを動かしている途中のワークフローの実行は、ジョブを再実行できない */
    private val runningRuns: Set<Long> = running.runs().toSet()

    /** 成功せずに終わったもの。実行するマシンが止まったジョブも、GitHub は取り消しと数えるため、どちらも原因を探す */
    val unsuccessful: List<Check> get() = failed + cancelled

    fun canRerun(check: Check): Boolean {
        val source = check.source as? CheckSource.ActionsJob ?: return false
        return source.runId !in runningRuns
    }

    /** 失敗か取り消しで終わった中で、再実行できるもの。GitHub は、失敗したジョブの再実行で、取り消したジョブも動かす */
    val rerunnableFailures: List<Check> get() = unsuccessful.filter(::canRerun)

    /** 最新の結果の中で、再実行できるもの */
    val rerunnable: List<Check> get() = (unsuccessful + passed + skipped).filter(::canRerun)

    /** 失敗したジョブを再実行できる、ワークフローの実行 */
    val rerunnableFailedRuns: List<Long> get() = rerunnableFailures.runs()

    /** すべてのジョブを再実行できる、ワークフローの実行 */
    val rerunnableRuns: List<Long> get() = rerunnable.runs()

    companion object {
        internal fun of(
            nodes: List<CheckNode>,
            sha: String?,
        ): Checks {
            val results = CheckResults.of(nodes)

            fun latest(result: CheckNode.Result) = results.latest.filter { it.result == result }.map { it.toCheck() }
            return Checks(
                sha = sha,
                // マージに必須のものを先に並べる
                failed =
                    latest(CheckNode.Result.Failed)
                        .sortedWith(compareByDescending<Check> { it.isRequired }.thenBy { it.name }),
                running = latest(CheckNode.Result.Running).sortedBy { it.name },
                passed = latest(CheckNode.Result.Passed).sortedBy { it.name },
                skipped = latest(CheckNode.Result.Skipped).sortedBy { it.name },
                cancelled = latest(CheckNode.Result.Cancelled).sortedBy { it.name },
                superseded =
                    results.superseded
                        .map { it.toCheck() }
                        .sortedWith(compareByDescending<Check> { it.startedAt }.thenBy { it.name }),
            )
        }
    }
}

/** チェックを動かした、ワークフローの実行 */
private fun List<Check>.runs(): List<Long> = mapNotNull { (it.source as? CheckSource.ActionsJob)?.runId }.distinct()

private fun CheckNode.toCheck(): Check {
    val job = jobId
    val run = runId
    val checkRun = checkRunId
    val source =
        when {
            job != null && run != null -> CheckSource.ActionsJob(job, run)
            checkRun != null -> CheckSource.CheckRun(checkRun)
            else -> CheckSource.Status
        }
    return Check(
        id = listOfNotNull(workflowName, label, job ?: checkRun).joinToString("/"),
        name = label,
        workflow = workflowName,
        result = result,
        isRequired = isRequired,
        startedAt = startedAt,
        completedAt = completedAt,
        source = source,
        url = detailsUrl ?: targetUrl,
        description = description,
    )
}

/** 失敗の原因として画面に見せる行。ファイルと行があれば [place] に持つ */
data class Cause(
    val lines: List<String>,
    /** 見せきれなかった原因の数。取れた範囲での数である */
    val more: Int = 0,
    val place: CausePlace? = null,
)

/** 原因のファイルと行。[position] は、PR の差分でその場所を開くときの指定で、PR が変更しないファイルでは null */
data class CausePlace(
    val path: String,
    val line: Int?,
    val position: DiffPosition?,
) {
    val label: String get() = placeText(path, line?.let { lineText(it) })
}

/** コピーする形にする。[cause] は、読めなかったときは null */
fun Check.toFailedCheck(cause: Cause?) =
    FailedCheck(
        name = name,
        workflow = workflow,
        excerpt = cause?.lines.orEmpty(),
        path = cause?.place?.path,
        line = cause?.place?.line,
        url = url,
    )
