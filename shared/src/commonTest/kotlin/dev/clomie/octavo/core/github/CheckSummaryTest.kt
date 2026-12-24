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
        assertEquals(CheckSummary.State.Passed, summary.state)
    }

    @Test
    fun treatsRequeuedCheckAsRunning() {
        val summary =
            summaryOf(
                run("CI", "test", "FAILURE", startedAt = "2026-01-01T00:00:00Z"),
                """{"__typename":"CheckRun","name":"test","status":"QUEUED","checkSuite":{"workflowRun":{"workflow":{"name":"CI"}}}}""",
            )

        assertEquals(CheckSummary(failed = emptyList(), running = 1, passed = 0), summary)
        assertEquals(CheckSummary.State.Running, summary.state)
    }

    @Test
    fun separatesSameNameInDifferentWorkflows() {
        val summary = summaryOf(run("CI", "test", "FAILURE"), run("Nightly", "test", "SUCCESS"))

        assertEquals(CheckSummary(failed = listOf("test"), running = 0, passed = 1), summary)
        assertEquals(CheckSummary.State.Failed, summary.state)
    }

    @Test
    fun ignoresSkippedChecks() {
        val summary = summaryOf(run("CI", "deploy", "SKIPPED"))

        assertEquals(CheckSummary(failed = emptyList(), running = 0, passed = 0), summary)
        assertEquals(CheckSummary.State.None, summary.state)
    }

    @Test
    fun treatsCancelledAndTimedOutAsFailed() {
        val summary = summaryOf(run("CI", "a", "CANCELLED"), run("CI", "b", "TIMED_OUT"), run("CI", "c", "NEUTRAL"))

        assertEquals(CheckSummary(failed = listOf("a", "b"), running = 0, passed = 1), summary)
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
