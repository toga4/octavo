package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class PullsApiTest {
    @Test
    fun readsLists() =
        runTest {
            val lists = api(LISTS).lists()

            val item = lists.mine.single()
            assertEquals(PullRequestRef("toga4", "octavo", 42), item.ref)
            assertEquals("差分を読みやすくする", item.title)
            assertEquals(
                "hana-k",
                item.reviewers
                    .single()
                    .actor.name,
            )
            assertEquals(1, item.unresolvedThreads)
            assertEquals(Instant.parse("2026-01-02T03:04:05Z"), item.updatedAt)
            assertEquals(emptyList(), lists.requested)
        }

    @Test
    fun readsStatuses() =
        runTest {
            val statuses = api(STATUSES).statuses(listOf("a", "b"))

            assertEquals(
                mapOf(
                    "a" to PullStatus(866, 88, isMergeable = true, CheckSummary(emptyList(), running = 0, passed = 1)),
                    "b" to PullStatus(1, 0, isMergeable = false, CheckSummary(emptyList(), running = 0, passed = 0)),
                ),
                statuses,
            )
        }

    private suspend fun api(response: String): PullsApi {
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        return PullsApi(GitHubClient(MockEngine { respond(response) }, session))
    }

    private companion object {
        // 読む権限の無い PR は null になり、errors が付く
        const val LISTS = """
            {"data": {
              "mine": {"nodes": [null, {
                "id": "a", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
                "updatedAt": "2026-01-02T03:04:05Z",
                "repository": {"name": "octavo", "owner": {"login": "toga4"}},
                "author": {"__typename": "User", "login": "toga4", "avatarUrl": "https://example.com/a.png"},
                "reviewRequests": {"nodes": [{"requestedReviewer": {"__typename": "User", "login": "hana-k"}}]},
                "latestOpinionatedReviews": {"nodes": []},
                "reviewThreads": {"nodes": [{"isResolved": true}, {"isResolved": false}]}
              }]},
              "requested": {"nodes": []}
            }, "errors": [{"message": "forbidden"}]}
        """
        const val STATUSES = """
            {"data": {"nodes": [
              {"id": "a", "additions": 866, "deletions": 88, "mergeStateStatus": "CLEAN",
               "commits": {"nodes": [{"commit": {"statusCheckRollup": {"contexts": {"nodes": [
                 {"__typename": "CheckRun", "name": "test", "status": "COMPLETED", "conclusion": "SUCCESS",
                  "startedAt": "2026-01-01T00:00:00Z", "checkSuite": {"app": {"name": "x"}, "workflowRun": null}}
               ]}}}}]}},
              {"id": "b", "additions": 1, "deletions": 0, "mergeStateStatus": "UNKNOWN",
               "commits": {"nodes": [{"commit": {"statusCheckRollup": null}}]}}
            ]}}
        """
    }
}
