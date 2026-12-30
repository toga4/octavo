package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef

internal val TestRun = RunRef(RepositoryRef("toga4", "octavo"), 5000)

/** REST API の実行の応答 */
internal fun runResponse(
    status: String = "completed",
    conclusion: String? = "success",
    attempt: Int = 1,
    branch: String = "wrap-long-lines",
    startedAt: String = "2026-01-01T00:00:00Z",
    event: String = "pull_request",
    path: String = ".github/workflows/ci.yaml",
    headRepository: String = "toga4/octavo",
) = """{"id": ${TestRun.id}, "name": "CI", "run_number": 207, "run_attempt": $attempt,
    "display_title": "長い行の見せ方を選べるようにする", "status": "$status", "conclusion": ${conclusion?.let { "\"$it\"" }},
    "event": "$event", "path": "$path", "head_repository": {"full_name": "$headRepository"}, "head_branch": "$branch", "head_sha": "7be20d1", "run_started_at": "$startedAt",
    "updated_at": "2026-01-01T00:05:00Z",
    "triggering_actor": {"login": "toga4", "avatar_url": "https://avatars.example.com/u/1?v=4", "type": "User"}}"""

/** REST API のジョブの応答 */
internal fun jobResponse(
    id: Long,
    name: String,
    conclusion: String? = "success",
    status: String = if (conclusion == null) "in_progress" else "completed",
    startedAt: String = "2026-01-01T00:00:10Z",
    completedAt: String? = if (conclusion == null) null else "2026-01-01T00:01:10Z",
    steps: String = "",
    attempt: Int = 1,
) =
    """{"id": $id, "node_id": "CR_$id", "name": "$name", "workflow_name": "CI", "run_attempt": $attempt, "status": "$status",
    "conclusion": ${conclusion?.let { "\"$it\"" }}, "started_at": "$startedAt",
    "completed_at": ${completedAt?.let { "\"$it\"" }}, "steps": [$steps]}"""

internal fun jobsResponse(vararg jobs: String) = """{"total_count": ${jobs.size}, "jobs": [${jobs.joinToString()}]}"""

internal fun stepResponse(
    number: Int,
    name: String,
    conclusion: String? = "success",
    startedAt: String = "2026-01-01T00:00:10Z",
) = """{"number": $number, "name": "$name", "status": "${if (conclusion == null) "in_progress" else "completed"}",
    "conclusion": ${conclusion?.let { "\"$it\"" }}, "started_at": "$startedAt", "completed_at": null}"""

/** REST API の、公開を待っている environment の応答 */
internal fun gateResponse(
    id: Long,
    name: String,
    canApprove: Boolean = true,
    reviewer: String? = """{"type": "User", "reviewer": {"id": 1, "login": "toga4"}}""",
    waitMinutes: Int = 0,
) = """{"environment": {"id": $id, "node_id": "EN_$id", "name": "$name"}, "wait_timer": $waitMinutes,
    "wait_timer_started_at": ${if (waitMinutes > 0) "\"2026-01-01T00:00:00Z\"" else null},
    "current_user_can_approve": $canApprove, "reviewers": [${reviewer.orEmpty()}]}"""
