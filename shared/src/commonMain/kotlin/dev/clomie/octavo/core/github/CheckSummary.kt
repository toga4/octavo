package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * コミットの CI の結果。
 *
 * GitHub の集計 (`statusCheckRollup.state`) は、やり直して成功したチェックの古い失敗も数えるため使わない。
 * ワークフローとチェックの名前が同じ結果のうち、最新のものだけを数え、スキップしたものを除く。
 */
data class CheckSummary(
    val failed: List<String>,
    val running: Int,
    val passed: Int,
    /** マージに必須のチェックが失敗している */
    val isBlocking: Boolean = false,
) {
    val state: State
        get() =
            when {
                failed.isNotEmpty() -> State.Failed
                running > 0 -> State.Running
                passed > 0 -> State.Passed
                else -> State.None
            }

    enum class State { Failed, Running, Passed, None }

    companion object {
        fun of(checks: List<CheckNode>): CheckSummary {
            val results =
                checks
                    .groupBy { it.key }
                    .values
                    // まだ始まっていないチェックは startedAt が無く、始まっているものより新しい
                    .map { runs -> runs.maxBy { it.startedAt ?: Instant.DISTANT_FUTURE } }
                    .groupBy { it.result }
            val failed = results[CheckNode.Result.Failed].orEmpty().sortedByDescending { it.isRequired }
            return CheckSummary(
                failed = failed.map { it.label }.distinct(),
                isBlocking = failed.any { it.isRequired },
                running = results[CheckNode.Result.Running].orEmpty().size,
                passed = results[CheckNode.Result.Passed].orEmpty().size,
            )
        }
    }
}

/** GraphQL の CheckRun と StatusContext を受け取る形。問い合わせには [FIELDS] を使う */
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
) {
    internal enum class Result { Passed, Failed, Running, Skipped }

    internal val label: String get() = name ?: context.orEmpty()

    internal val key: Pair<String?, String>
        get() = Pair(checkSuite?.workflowRun?.workflow?.name ?: checkSuite?.app?.name, label)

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
    }
}

/** GraphQL の `commits(last: 1)` から、最新のコミットのチェックを読む形 */
@Serializable
class CommitNode(
    val commit: Commit,
) {
    @Serializable
    class Commit(
        val committedDate: Instant? = null,
        val statusCheckRollup: Rollup? = null,
    )

    @Serializable
    class Rollup(
        val contexts: Nodes<CheckNode>,
    )
}
