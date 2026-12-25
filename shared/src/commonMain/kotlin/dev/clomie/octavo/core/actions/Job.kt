package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration
import kotlin.time.Instant

/** 実行の中のジョブ 1 つ */
data class Job(
    val ref: JobRef,
    /** GraphQL での ID。注意を読むときに使う */
    val nodeId: String,
    val name: String,
    val workflow: String?,
    /** 実行の何回目のジョブか。動かし直すと、番号の違う別のジョブになる */
    val attempt: Int,
    val state: RunState,
    /** 動き始めた時刻。まだ動いていなければ null */
    val startedAt: Instant?,
    val completedAt: Instant?,
    val steps: List<Step>,
) {
    val currentStep: Step? get() = steps.firstOrNull { it.state == RunState.Running }

    /** 失敗の原因の読み込みと、Claude に渡す文に使う形 */
    fun toCheck() =
        Check(
            id = "${ref.id}",
            name = name,
            workflow = workflow,
            result = CheckNode.Result.Failed,
            isRequired = false,
            startedAt = startedAt,
            completedAt = completedAt,
            source = CheckSource.ActionsJob(jobId = ref.id, runId = ref.run.id),
            url = ref.url,
            description = null,
        )
}

/** ジョブの中のステップ 1 つ */
data class Step(
    val number: Int,
    val name: String,
    val state: RunState,
    val startedAt: Instant?,
    val completedAt: Instant?,
)

/** 動いた時間。まだ動いていれば、[now] までの時間。動かなかったものは null */
fun Job.elapsed(now: Instant): Duration? = elapsed(state, startedAt, completedAt, now)

fun Step.elapsed(now: Instant): Duration? = elapsed(state, startedAt, completedAt, now)

private fun elapsed(
    state: RunState,
    startedAt: Instant?,
    completedAt: Instant?,
    now: Instant,
): Duration? =
    if (state == RunState.Skipped || startedAt == null) {
        null
    } else {
        ((completedAt ?: now) - startedAt).coerceAtLeast(Duration.ZERO)
    }

/** [run] のすべてのジョブ。[attempt] が null なら、ジョブごとに最後の結果を読む */
suspend fun GitHubClient.jobs(
    run: RunRef,
    attempt: Int? = null,
): List<Job> {
    val path = run.path + attempt?.let { listOf("attempts", "$it") }.orEmpty() + "jobs"
    return allPages { page ->
        get<JobsPage>(path, mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page")).jobs
    }.map { it.toJob(run) }
}

@Serializable
private class JobsPage(
    val jobs: List<JobNode>,
)

/** REST API のジョブ */
@Serializable
class JobNode(
    private val id: Long,
    @SerialName("node_id") private val nodeId: String,
    private val name: String,
    @SerialName("workflow_name") private val workflow: String? = null,
    @SerialName("run_attempt") private val attempt: Int = 1,
    private val status: String,
    private val conclusion: String? = null,
    @SerialName("started_at") private val startedAt: Instant? = null,
    @SerialName("completed_at") private val completedAt: Instant? = null,
    private val steps: List<StepNode> = emptyList(),
) {
    fun toJob(run: RunRef): Job {
        val state = RunState.of(status, conclusion)
        // まだ動いていないジョブの started_at は、ジョブを作った時刻である
        val hasStarted = state != RunState.Queued && state != RunState.Waiting
        return Job(
            ref = JobRef(run, id),
            nodeId = nodeId,
            name = name,
            workflow = workflow,
            attempt = attempt,
            state = state,
            startedAt = startedAt.takeIf { hasStarted },
            completedAt = completedAt,
            steps = steps.map { it.toStep() }.sortedBy { it.number },
        )
    }
}

@Serializable
class StepNode(
    private val number: Int,
    private val name: String,
    private val status: String,
    private val conclusion: String? = null,
    @SerialName("started_at") private val startedAt: Instant? = null,
    @SerialName("completed_at") private val completedAt: Instant? = null,
) {
    internal fun toStep() = Step(number, name, RunState.of(status, conclusion), startedAt, completedAt)
}
