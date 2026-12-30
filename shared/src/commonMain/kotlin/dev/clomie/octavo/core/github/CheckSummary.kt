package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * コミットの CI の結果。
 *
 * GitHub の集計 (`statusCheckRollup.state`) は、やり直して成功したチェックの古い失敗も数えるため使わない。
 * [CheckResults] の最新の結果だけを数え、スキップしたものを除く。
 */
data class CheckSummary(
    val failed: List<String>,
    val running: Int,
    val passed: Int,
    /** 取り消したもの。失敗ではないが、成功とも数えない */
    val cancelled: Int = 0,
    /** 人の承認を待っていて、チェックをまだ作っていない、ワークフローの実行の数。[HeldRun.FIELDS] を読む画面だけで数える */
    val held: Int = 0,
    /** マージに必須のチェックが失敗している */
    val isBlocking: Boolean = false,
    /** チェックが多く、一部だけを数えた */
    val isPartial: Boolean = false,
) {
    /** 失敗したもの・動いているもの・取り消したもの・承認を待っているものが無い */
    val isClear: Boolean get() = failed.isEmpty() && running == 0 && cancelled == 0 && held == 0

    /** 終わったチェックがあり、すべて成功した */
    val isPassed: Boolean get() = isClear && passed > 0

    val isEmpty: Boolean get() = isClear && passed == 0

    companion object {
        fun of(checks: List<CheckNode>): CheckSummary {
            val results = CheckResults.of(checks).latest.groupBy { it.result }
            val failed = results[CheckNode.Result.Failed].orEmpty().sortedByDescending { it.isRequired }
            return CheckSummary(
                failed = failed.map { it.label }.distinct(),
                isBlocking = failed.any { it.isRequired },
                running = results[CheckNode.Result.Running].orEmpty().size,
                passed = results[CheckNode.Result.Passed].orEmpty().size,
                cancelled = results[CheckNode.Result.Cancelled].orEmpty().size,
            )
        }
    }
}

/** GraphQL の CheckRun と StatusContext を受け取る形。問い合わせには [FIELDS] か [DETAIL_FIELDS] を使う */
@Serializable
class CheckNode(
    @SerialName("__typename") private val type: String,
    private val name: String? = null,
    private val status: String? = null,
    private val conclusion: String? = null,
    internal val startedAt: Instant? = null,
    internal val isRequired: Boolean = false,
    private val checkSuite: Suite? = null,
    private val context: String? = null,
    private val state: String? = null,
    // ここから下は DETAIL_FIELDS だけが読む
    private val databaseId: Long? = null,
    internal val detailsUrl: String? = null,
    internal val completedAt: Instant? = null,
    internal val description: String? = null,
    internal val targetUrl: String? = null,
) {
    enum class Result { Passed, Failed, Running, Skipped, Cancelled }

    internal val label: String get() = name ?: context.orEmpty()

    internal val workflowName: String? get() = checkSuite?.workflowRun?.workflow?.name

    internal val key: Pair<String?, String>
        get() = Pair(workflowName ?: checkSuite?.app?.name, label)

    /** GitHub Actions のジョブの番号。ジョブのログと再実行に使う。Actions 以外のチェックでは null */
    internal val jobId: Long? get() = if (checkSuite?.workflowRun == null) null else databaseId

    /** Actions のジョブを動かしたワークフローの実行の番号 */
    internal val runId: Long? get() = checkSuite?.workflowRun?.databaseId

    /** Actions 以外のチェックの番号。annotation と出力の読み込みに使う */
    internal val checkRunId: Long? get() = if (type == "CheckRun") databaseId else null

    internal val result: Result
        get() =
            if (type == "StatusContext") {
                when (state) {
                    "SUCCESS" -> Result.Passed
                    "PENDING", "EXPECTED" -> Result.Running
                    else -> Result.Failed
                }
            } else {
                when {
                    status != "COMPLETED" -> Result.Running
                    conclusion == "SUCCESS" || conclusion == "NEUTRAL" -> Result.Passed
                    conclusion == "SKIPPED" -> Result.Skipped
                    conclusion == "CANCELLED" || conclusion == "STALE" -> Result.Cancelled
                    else -> Result.Failed
                }
            }

    @Serializable
    class Suite(
        val app: Named? = null,
        val workflowRun: WorkflowRun? = null,
    )

    @Serializable
    class WorkflowRun(
        val databaseId: Long? = null,
        val workflow: Named? = null,
    )

    @Serializable
    class Named(
        val name: String? = null,
    )

    companion object {
        const val FIELDS =
            "__typename " +
                "... on CheckRun { name status conclusion startedAt " +
                "checkSuite { app { name } workflowRun { workflow { name } } } } " +
                "... on StatusContext { context state }"

        /** [FIELDS] に、CI の結果の画面が要る項目を足す。一覧の問い合わせには使わない */
        const val DETAIL_FIELDS =
            "$FIELDS " +
                "... on CheckRun { databaseId detailsUrl completedAt checkSuite { workflowRun { databaseId } } } " +
                "... on StatusContext { description targetUrl }"
    }
}

/**
 * 同じワークフローと名前のチェックのうち、最新の結果と、それより古い結果。
 *
 * 古い結果は、やり直す前の結果である。数えるときは、最新の結果だけを使う。
 */
internal class CheckResults(
    val latest: List<CheckNode>,
    val superseded: List<CheckNode>,
) {
    companion object {
        fun of(checks: List<CheckNode>): CheckResults {
            val groups =
                checks.groupBy { it.key }.values.map { runs ->
                    // まだ始まっていないチェックは startedAt が無く、始まっているものより新しい
                    val newest = runs.maxBy { it.startedAt ?: Instant.DISTANT_FUTURE }
                    newest to runs.filter { it !== newest }
                }
            return CheckResults(groups.map { it.first }, groups.flatMap { it.second })
        }
    }
}
