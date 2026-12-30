package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.post
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** GitHub Actions の実行とジョブを、動かし直すか止めるか、始めることや公開を承認する */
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

    /** 承認を待っている [run] を始める。GitHub は、fork からの PR の実行しか受け付けない */
    suspend fun approve(run: RunRef) = post(run, "approve")

    /** [run] が待っている environment。何も待っていなければ空 */
    suspend fun gates(run: RunRef): List<Gate> =
        gitHub.get<List<GateNode>>(run.path + "pending_deployments").map { it.toGate() }

    /** [environments] への公開を承認するか、却下する */
    suspend fun review(
        run: RunRef,
        environments: Set<Long>,
        isApproved: Boolean,
        comment: String,
    ) {
        val _ =
            gitHub.post<JsonElement>(run.path + "pending_deployments") {
                putJsonArray("environment_ids") { environments.forEach { add(it) } }
                put("state", if (isApproved) "approved" else "rejected")
                put("comment", comment)
            }
    }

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
