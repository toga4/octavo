package dev.clomie.octavo.core.checks

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.nodes
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode

internal val ChecksPull = PullRequestRef("toga4", "octavo", 42)

/** GraphQL の問い合わせの本文と、REST の要求を見て応答を決める GitHub */
internal suspend fun checksGitHub(
    handler: suspend MockRequestHandleScope.(request: HttpRequestData, body: String) -> HttpResponseData,
): Pair<GitHubClient, MockEngine> {
    val engine = testEngine { handler(it, it.body.toByteArray().decodeToString()) }
    val session = Session(FakeTokenStore("token-1")).apply { restore() }
    return GitHubClient(engine, session) to engine
}

internal fun MockRequestHandleScope.status(
    status: HttpStatusCode,
    message: String,
): HttpResponseData = respond("""{"message": "$message"}""", status)

/** 最新のコミットのチェックを返す、CI の結果の画面の問い合わせへの応答 */
internal fun checksResponse(
    vararg checks: String,
    next: String? = null,
    sha: String = "7be20d1",
    isMine: Boolean = true,
) =
    """{"data": {"repository": {"pullRequest": {"id": "pull-1", "viewerDidAuthor": $isMine, "commits": {"nodes": [{"commit": {"oid": "$sha",
    "statusCheckRollup": {"contexts": ${nodes(*checks, next = next)}}}}]}}}}}"""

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
