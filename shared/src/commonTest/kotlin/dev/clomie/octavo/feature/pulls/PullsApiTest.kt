package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class PullsApiTest {
    @Test
    fun readsLists() =
        runTest {
            val lists = api { if ("author:@me" in it) page(item("a")) else page() }.lists()

            val item = lists.mine.single()
            assertEquals(PullRequestRef("toga4", "octavo", 42), item.ref)
            assertEquals("差分を読みやすくする", item.title)
            assertEquals(listOf("hana-k"), item.reviewers.map { it.actor.name })
            assertEquals(PartialCount(1), item.unresolvedThreads)
            assertEquals(Instant.parse("2026-01-02T03:04:05Z"), item.updatedAt)
            assertEquals(emptyList(), lists.requested)
            assertNull(lists.error)
        }

    @Test
    fun readsEveryPageOfLists() =
        runTest {
            val lists =
                api {
                    when {
                        "author:@me" !in it -> page()
                        "cursor-1" in it -> page(item("b"))
                        else -> page(item("a"), next = "cursor-1")
                    }
                }.lists()

            assertEquals(listOf("a", "b"), lists.mine.map { it.id })
        }

    @Test
    fun reportsUnreadablePulls() =
        runTest {
            val lists = api { page("null", item("a"), error = "OAuth App access restrictions") }.lists()

            assertEquals(listOf("a"), lists.mine.map { it.id })
            assertEquals("OAuth App access restrictions", lists.error)
        }

    @Test
    fun showsThatThreadsAreNotAllCounted() =
        runTest {
            val lists = api { page(item("a", hasMoreThreads = true)) }.lists()

            assertEquals(
                "1+",
                lists.mine
                    .single()
                    .unresolvedThreads
                    .toString(),
            )
        }

    @Test
    fun readsStatuses() =
        runTest {
            val response =
                """{"data": {"nodes": [
                  null,
                  {"id": "a", "additions": 866, "deletions": 88, "mergeStateStatus": "CLEAN",
                   "commits": {"nodes": [${commit(check("test", "SUCCESS"))}]}},
                  {"id": "b", "additions": 1, "deletions": 0, "mergeStateStatus": "UNKNOWN",
                   "commits": {"nodes": [{"commit": {"statusCheckRollup": null}}]}}
                ]}, "errors": [{"message": "forbidden"}]}"""

            assertEquals(
                mapOf(
                    "a" to PullStatus(866, 88, isMergeable = true, CheckSummary(emptyList(), running = 0, passed = 1)),
                    "b" to PullStatus(1, 0, isMergeable = false, CheckSummary(emptyList(), running = 0, passed = 0)),
                ),
                api { response }.statuses(listOf("a", "b", "c")),
            )
        }

    @Test
    fun readsEveryPageOfChecks() =
        runTest {
            val api =
                api {
                    if ("cursor-1" in it) {
                        """{"data": {"node": {"commits": {"nodes": [${commit(check("lint", "FAILURE"))}]}}}}"""
                    } else {
                        """{"data": {"nodes": [
                          {"id": "a", "additions": 1, "deletions": 0, "mergeStateStatus": "BLOCKED",
                           "commits": {"nodes": [${commit(check("test", "SUCCESS"), next = "cursor-1")}]}}
                        ]}}"""
                    }
                }

            val checks = api.statuses(listOf("a")).getValue("a").checks

            assertEquals(CheckSummary(failed = listOf("lint"), running = 0, passed = 1), checks)
        }

    /** 問い合わせの本文から [answer] が決めた応答を返す GitHub につなぐ */
    private suspend fun api(answer: (String) -> String): PullsApi {
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        val engine = MockEngine { respond(answer(it.body.toByteArray().decodeToString())) }
        return PullsApi(GitHubClient(engine, session))
    }

    private fun page(
        vararg items: String,
        next: String? = null,
        error: String? = null,
    ): String {
        val errors = error?.let { """, "errors": [{"message": "$it"}]""" }.orEmpty()
        return """{"data": {"search": {${pageInfo(next)}, "nodes": [${items.joinToString()}]}}$errors}"""
    }

    private fun item(
        id: String,
        hasMoreThreads: Boolean = false,
    ) = """{
          "id": "$id", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"login": "toga4"}},
          "author": {"__typename": "User", "login": "toga4", "avatarUrl": "https://example.com/a.png"},
          "reviewRequests": {${pageInfo()}, "nodes": [
            {"requestedReviewer": {"__typename": "User", "login": "hana-k"}}
          ]},
          "latestOpinionatedReviews": null,
          "reviewThreads": {
            ${pageInfo("cursor-1".takeIf { hasMoreThreads })},
            "nodes": [{"isResolved": true}, {"isResolved": false}]
          }
        }"""

    private fun commit(
        check: String,
        next: String? = null,
    ) = """{"commit": {"statusCheckRollup": {"contexts": {${pageInfo(next)}, "nodes": [$check]}}}}"""

    private fun check(
        name: String,
        conclusion: String,
    ) = """{"__typename": "CheckRun", "name": "$name", "status": "COMPLETED", "conclusion": "$conclusion"}"""

    private fun pageInfo(next: String? = null) =
        """"pageInfo": {"hasNextPage": ${next != null}, "endCursor": ${next?.let { "\"$it\"" }}}"""
}
