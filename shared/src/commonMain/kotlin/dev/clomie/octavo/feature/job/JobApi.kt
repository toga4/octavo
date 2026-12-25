package dev.clomie.octavo.feature.job

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.JobNode
import dev.clomie.octavo.core.actions.RunNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.optional
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** ジョブと、ジョブを含む実行の番号 */
data class JobPage(
    val job: Job,
    val runNumber: Int,
    /** 実行の最後の回。ジョブを動かし直すと 1 増える */
    val lastAttempt: Int,
    /** このジョブか、実行のほかのジョブが動いている */
    val isRunActive: Boolean,
) {
    /** 動かし直せるのは、最後の回のジョブだけで、どのジョブも動いていないときに限る */
    val canRerun: Boolean get() = !isRunActive && job.attempt == lastAttempt
}

class JobApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun load(ref: JobRef): JobPage =
        coroutineScope {
            val (owner, name) = ref.run.repository
            val job = async { gitHub.get<JobNode>("repos", owner, name, "actions", "jobs", "${ref.id}") }
            val run = async { gitHub.get<RunNode>(ref.run.path) }
            val loaded = job.await().toJob(ref.run)
            run.await().let { JobPage(loaded, it.number, it.attempt, loaded.state.isActive || it.state.isActive) }
        }

    /** 終わった [job] のログ。期限が切れたか、ジョブがログを書かなかったときは null を返す */
    suspend fun log(job: Job): JobLog? {
        val (owner, name) = job.ref.run.repository
        val tail =
            optional {
                gitHub.downloadTail(
                    "repos",
                    owner,
                    name,
                    "actions",
                    "jobs",
                    "${job.ref.id}",
                    "logs",
                    maxBytes = MAX_BYTES,
                )
            } ?: return null
        return withContext(computation) { readJobLog(tail, job.steps) }
    }

    private companion object {
        /** 端末のメモリと通信の時間に収まる大きさ。普通のログは 1 MB より小さい */
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
