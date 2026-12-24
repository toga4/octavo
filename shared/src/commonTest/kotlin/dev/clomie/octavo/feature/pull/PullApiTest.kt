package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class PullApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)

    @Test
    fun readsAllPagesOfChecks() =
        runTest {
            val engine =
                engineOf(
                    pull(checks = check("test", "SUCCESS"), nextPage = "cursor-1"),
                    pull(checks = check("lint", "FAILURE", isRequired = true)),
                )

            val pull = api(engine).load(ref)

            assertEquals(CheckSummary(listOf("lint"), running = 0, passed = 1, isBlocking = true), pull.checks)
            assertContains(
                engine.requestHistory
                    .last()
                    .body
                    .toByteArray()
                    .decodeToString(),
                "\"after\":\"cursor-1\"",
            )
        }

    @Test
    fun readsState() =
        runTest {
            suspend fun stateOf(
                state: String,
                isDraft: Boolean,
            ) = api(engineOf(pull(state = state, isDraft = isDraft))).load(ref).state

            assertEquals(PullState.Draft, stateOf("OPEN", isDraft = true))
            assertEquals(PullState.Open, stateOf("OPEN", isDraft = false))
            assertEquals(PullState.Closed, stateOf("CLOSED", isDraft = true))
            assertEquals(PullState.Merged, stateOf("MERGED", isDraft = false))
        }

    @Test
    fun readsWhetherApprovalIsNeeded() =
        runTest {
            suspend fun satisfied(decision: String?) =
                api(engineOf(pull(reviewDecision = decision))).load(ref).isReviewSatisfied

            assertEquals(null, satisfied(null))
            assertEquals(true, satisfied("APPROVED"))
            assertEquals(false, satisfied("REVIEW_REQUIRED"))
        }

    @Test
    fun changesState() =
        runTest {
            val engine = engineOf(pull(), """{"data":{"closePullRequest":{"clientMutationId":null}}}""")
            val api = api(engine)

            api.perform(PullAction.Close, api.load(ref))

            val body =
                engine.requestHistory
                    .last()
                    .body
                    .toByteArray()
                    .decodeToString()
            assertContains(body, "closePullRequest(input: {pullRequestId: \$id})")
            assertContains(body, "\"id\":\"pull-1\"")
        }

    private fun engineOf(vararg responses: String): MockEngine {
        val queue = ArrayDeque(responses.toList())
        return MockEngine { respond(queue.removeFirst()) }
    }

    private suspend fun api(engine: MockEngine): PullApi {
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        return PullApi(GitHubClient(engine, session))
    }

    private fun check(
        name: String,
        conclusion: String,
        isRequired: Boolean = false,
    ) = """{"__typename":"CheckRun","name":"$name","status":"COMPLETED","conclusion":"$conclusion",
        "startedAt":"2026-01-01T00:00:00Z","isRequired":$isRequired}"""

    private fun pull(
        state: String = "OPEN",
        isDraft: Boolean = false,
        reviewDecision: String? = null,
        checks: String = "",
        nextPage: String? = null,
    ) = """
        {"data": {"repository": {"pullRequest": {
          "id": "pull-1", "title": "差分を読みやすくする", "body": "本文", "state": "$state", "isDraft": $isDraft,
          "createdAt": "2026-01-02T03:04:05Z", "additions": 1, "deletions": 2, "changedFiles": 3,
          "headRefName": "line-display", "baseRefName": "main", "viewerCanUpdate": true,
          "reviewDecision": ${reviewDecision?.let { "\"$it\"" }},
          "commits": {"totalCount": 3},
          "lastCommit": {"nodes": [{"commit": {"committedDate": "2026-01-02T03:04:05Z", "statusCheckRollup": {
            "contexts": {
              "pageInfo": {"hasNextPage": ${nextPage != null}, "endCursor": ${nextPage?.let { "\"$it\"" }}},
              "nodes": [$checks]
            }
          }}}]}
        }}}}
    """
}
