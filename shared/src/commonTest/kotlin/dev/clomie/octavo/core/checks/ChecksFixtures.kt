package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.nodes

internal val ChecksPull = PullRequestRef("toga4", "octavo", 42)
internal val PullSubject = ChecksSubject.Pull(ChecksPull)
internal val CommitSubject = ChecksSubject.Commit(ChecksPull.repository, "7be20d1")

/** 1 つのコミットのチェックを読む問い合わせへの応答 */
internal fun commitChecksResponse(
    vararg checks: String,
    next: String? = null,
) = """{"data": {"repository": {"object": {"oid": "7be20d1", "id": "commit-1",
    "statusCheckRollup": {"contexts": ${nodes(*checks, next = next)}}}}}}"""

/** 1 つ目の親のチェックを読む問い合わせへの応答 */
internal fun parentChecksResponse(vararg checks: String): String {
    val parent = """{"statusCheckRollup": {"contexts": ${nodes(*checks)}}}"""
    return """{"data": {"repository": {"object": {"parents": ${nodes(parent)}}}}}"""
}

/** 最新のコミットのチェックを返す、CI の結果の画面の問い合わせへの応答 */
internal fun checksResponse(
    vararg checks: String,
    next: String? = null,
    sha: String = "7be20d1",
    isMine: Boolean = true,
    /** [suite] の一覧 */
    suites: String = nodes(),
    isFromFork: Boolean = false,
    isClosed: Boolean = false,
    permission: String = "ADMIN",
) = """{"data": {"repository": {"pullRequest": {"id": "pull-1", "viewerDidAuthor": $isMine,
    "isCrossRepository": $isFromFork, "closed": $isClosed, "repository": {"viewerPermission": "$permission"},
    "commits": {"nodes": [{"commit": {"oid": "$sha", "checkSuites": $suites,
    "statusCheckRollup": {"contexts": ${nodes(*checks, next = next)}}}}]}}}}}"""

/** ワークフローの実行 1 つの、チェックのまとまり */
internal fun suite(
    workflow: String,
    runId: Long,
    conclusion: String?,
) = """{"conclusion": ${conclusion?.let { "\"$it\"" }},
    "workflowRun": {"databaseId": $runId, "workflow": {"name": "$workflow"}}}"""

/** 続きのページへの応答 */
internal fun nextChecksResponse(vararg checks: String) =
    """{"data": {"node": {"commits": {"nodes": [{"commit": {"statusCheckRollup": {"contexts": ${nodes(*checks)}}}}]}}}}"""

/** GitHub Actions のジョブ */
internal fun job(
    name: String,
    conclusion: String? = "SUCCESS",
    workflow: String = "CI",
    jobId: Long = name.hashCode().toLong() and 0xFFFFFF,
    runId: Long = 5000,
    startedAt: String? = "2026-01-01T00:00:00Z",
    completedAt: String? = "2026-01-01T00:01:12Z",
    isRequired: Boolean = false,
) =
    """{"__typename": "CheckRun", "name": "$name", "status": "${if (conclusion == null) "IN_PROGRESS" else "COMPLETED"}",
    "conclusion": ${conclusion?.let { "\"$it\"" }}, "startedAt": ${startedAt?.let { "\"$it\"" }},
    "completedAt": ${completedAt?.let { "\"$it\"" }}, "isRequired": $isRequired,
    "databaseId": $jobId, "detailsUrl": "https://github.com/toga4/octavo/actions/runs/$runId/job/$jobId",
    "checkSuite": {"app": {"name": "GitHub Actions"}, "workflowRun": {"databaseId": $runId, "workflow": {"name": "$workflow"}}}}"""

/** GitHub Actions 以外のアプリのチェック */
internal fun appCheck(
    name: String,
    conclusion: String = "FAILURE",
    checkRunId: Long = 77,
) = """{"__typename": "CheckRun", "name": "$name", "status": "COMPLETED", "conclusion": "$conclusion",
    "startedAt": "2026-01-01T00:00:00Z", "completedAt": "2026-01-01T00:00:30Z", "isRequired": false,
    "databaseId": $checkRunId, "detailsUrl": "https://scanner.example.com/runs/$checkRunId",
    "checkSuite": {"app": {"name": "Scanner"}}}"""

/** コミットのステータス */
internal fun statusContext(
    context: String,
    state: String = "FAILURE",
    description: String? = null,
) = """{"__typename": "StatusContext", "context": "$context", "state": "$state",
    "description": ${description?.let { "\"$it\"" }}, "targetUrl": "https://ci.example.com/$context"}"""

/** ログの各行に、Actions が付ける時刻を付ける */
internal fun logOf(vararg lines: String) = lines.joinToString("\n") { "2026-01-01T00:00:00.0000000Z $it" }
