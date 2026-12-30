package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals

class CheckSummaryTest {
    @Test
    fun countsLatestResultOfSameCheck() {
        val summary =
            summaryOf(
                run("CI", "test", "FAILURE", startedAt = "2026-01-01T00:00:00Z"),
                run("CI", "test", "SUCCESS", startedAt = "2026-01-01T01:00:00Z"),
            )

        assertEquals(CheckSummary(failed = emptyList(), running = 0, passed = 1), summary)
    }

    @Test
    fun treatsRequeuedCheckAsRunning() {
        val summary =
            summaryOf(
                run("CI", "test", "FAILURE", startedAt = "2026-01-01T00:00:00Z"),
                """{"__typename":"CheckRun","name":"test","status":"QUEUED","checkSuite":{"workflowRun":{"workflow":{"name":"CI"}}}}""",
            )

        assertEquals(CheckSummary(failed = emptyList(), running = 1, passed = 0), summary)
    }

    @Test
    fun separatesSameNameInDifferentWorkflows() {
        val summary = summaryOf(run("CI", "test", "FAILURE"), run("Nightly", "test", "SUCCESS"))

        assertEquals(CheckSummary(failed = listOf("test"), running = 0, passed = 1), summary)
    }

    @Test
    fun ignoresSkippedChecks() {
        val summary = summaryOf(run("CI", "deploy", "SKIPPED"))

        assertEquals(CheckSummary(failed = emptyList(), running = 0, passed = 0), summary)
    }

    @Test
    fun treatsTimedOutAsFailed() {
        val summary = summaryOf(run("CI", "a", "TIMED_OUT"), run("CI", "b", "NEUTRAL"))

        assertEquals(CheckSummary(failed = listOf("a"), running = 0, passed = 1), summary)
    }

    /** 取り消したものは、失敗とも、すべて成功とも見せない */
    @Test
    fun separatesCancelled() {
        val summary = summaryOf(run("CI", "a", "CANCELLED"), run("CI", "b", "SUCCESS"))

        assertEquals(CheckSummary(failed = emptyList(), running = 0, passed = 1, cancelled = 1), summary)
        assertEquals(false, summary.isPassed)
        assertEquals(false, summaryOf(run("CI", "a", "CANCELLED")).isEmpty)
    }

    /** 承認を待っているワークフローがあれば、ほかがすべて成功していても、成功とは見せない */
    @Test
    fun separatesHeldRuns() {
        val passed = summaryOf(run("CI", "a", "SUCCESS"))

        assertEquals(true, passed.isPassed)
        assertEquals(false, passed.copy(held = 1).isPassed)
        assertEquals(false, summaryOf().copy(held = 1).isEmpty)
    }

    @Test
    fun readsCommitStatuses() {
        val summary =
            summaryOf(
                """{"__typename":"StatusContext","context":"deploy","state":"SUCCESS"}""",
                """{"__typename":"StatusContext","context":"coverage","state":"PENDING"}""",
                """{"__typename":"StatusContext","context":"license","state":"ERROR"}""",
            )

        assertEquals(CheckSummary(failed = listOf("license"), running = 1, passed = 1), summary)
    }

    @Test
    fun splitsLatestResultFromSupersededOnes() {
        val checks =
            listOf(
                run("CI", "test", "FAILURE", startedAt = "2026-01-01T00:00:00Z"),
                run("CI", "test", "SUCCESS", startedAt = "2026-01-01T01:00:00Z"),
                run("Nightly", "test", "FAILURE"),
            ).map { GitHubJson.decodeFromString<CheckNode>(it) }

        val results = CheckResults.of(checks)

        assertEquals(
            listOf("CI" to CheckNode.Result.Passed, "Nightly" to CheckNode.Result.Failed),
            results.latest.map { it.workflowName to it.result },
        )
        assertEquals(listOf(CheckNode.Result.Failed), results.superseded.map { it.result })
        assertEquals(CheckSummary.of(checks), CheckSummary.of(results.latest))
    }

    @Test
    fun countsSameNameInTwoWorkflowsAsOneFailedName() {
        val summary = summaryOf(run("CI", "test", "FAILURE"), run("Nightly", "test", "FAILURE"))

        // 同じ名前の失敗は、PR の概要では 1 つに数える。CI の結果の画面は、ワークフローごとに別の行にする
        assertEquals(listOf("test"), summary.failed)
    }

    @Test
    fun readsIdsOfActionsJob() {
        val job =
            GitHubJson.decodeFromString<CheckNode>(
                """{"__typename":"CheckRun","name":"lint","databaseId":159649110240,"status":"COMPLETED","conclusion":"FAILURE",
                "checkSuite":{"workflowRun":{"databaseId":51648730430,"workflow":{"name":"CI"}}}}""",
            )
        val external =
            GitHubJson.decodeFromString<CheckNode>(
                """{"__typename":"CheckRun","name":"scan","databaseId":99,"status":"COMPLETED","conclusion":"FAILURE",
                "checkSuite":{"app":{"name":"Scanner"}}}""",
            )

        assertEquals(listOf(159649110240L, 51648730430L, 159649110240L), listOf(job.jobId, job.runId, job.checkRunId))
        assertEquals(listOf(null, null, 99L), listOf(external.jobId, external.runId, external.checkRunId))
    }

    private fun summaryOf(vararg checks: String) =
        CheckSummary.of(checks.map { GitHubJson.decodeFromString<CheckNode>(it) })

    private fun run(
        workflow: String,
        name: String,
        conclusion: String,
        startedAt: String = "2026-01-01T00:00:00Z",
    ) =
        """{"__typename":"CheckRun","name":"$name","status":"COMPLETED","conclusion":"$conclusion","startedAt":"$startedAt",
        "checkSuite":{"workflowRun":{"workflow":{"name":"$workflow"}}}}"""
}
