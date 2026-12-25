package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.post
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** GitHub Actions の実行とジョブを、動かし直すか止める */
class ActionsApi(
    private val gitHub: GitHubClient,
) {
    /** すべてのジョブを動かし直す。[withDebugLog] なら、GitHub が細かいログも書く */
    suspend fun rerun(
        run: RunRef,
        withDebugLog: Boolean = false,
    ) = post(run, "rerun", withDebugLog)

    /** 失敗したジョブと、その後に動くジョブだけを動かし直す */
    suspend fun rerunFailedJobs(
        run: RunRef,
        withDebugLog: Boolean = false,
    ) = post(run, "rerun-failed-jobs", withDebugLog)

    /** 1 つのジョブと、その後に動くジョブだけを動かし直す */
    suspend fun rerunJob(job: JobRef) {
        val (owner, name) = job.run.repository
        gitHub.post("repos", owner, name, "actions", "jobs", "${job.id}", "rerun")
    }

    /** 動いている実行を取り消す。GitHub は、受け付けた後に、ジョブの後始末を待ってから止める */
    suspend fun cancel(run: RunRef) = post(run, "cancel")

    /** 後始末を待たずに、すぐに取り消す。[cancel] で止まらない実行に使う */
    suspend fun forceCancel(run: RunRef) = post(run, "force-cancel")

    private suspend fun post(
        run: RunRef,
        operation: String,
        withDebugLog: Boolean = false,
    ) {
        val (owner, name) = run.repository
        val body = buildJsonObject { if (withDebugLog) put("enable_debug_logging", true) }
        gitHub.post("repos", owner, name, "actions", "runs", "${run.id}", operation, body = body)
    }
}
