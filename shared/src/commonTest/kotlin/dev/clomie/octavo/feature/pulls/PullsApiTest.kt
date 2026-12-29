package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.found
import dev.clomie.octavo.nodes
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
                  {"id": "a", "additions": 866, "deletions": 88,
                   "commits": {"nodes": [${commit(check("test", "SUCCESS"))}]}},
                  {"id": "b", "additions": 1, "deletions": 0,
                   "commits": {"nodes": [{"commit": {"statusCheckRollup": null}}]}}
                ]}, "errors": [{"message": "forbidden"}]}"""

            assertEquals(
                mapOf(
                    "a" to PullStatus(866, 88, CheckSummary(emptyList(), running = 0, passed = 1)),
                    "b" to PullStatus(1, 0, CheckSummary(emptyList(), running = 0, passed = 0)),
                ),
                api { response }.lastStatuses("a", "b", "c"),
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
                          {"id": "a", "additions": 1, "deletions": 0,
                           "commits": {"nodes": [${commit(check("test", "SUCCESS"), next = "cursor-1")}]}}
                        ]}}"""
                    }
                }

            val checks = api.lastStatuses("a").getValue("a").checks

            assertEquals(CheckSummary(failed = listOf("lint"), running = 0, passed = 1), checks)
        }

    private suspend fun api(answer: suspend (String) -> String) = PullsApi(fakeGitHub(answer))

    /** 読み終えたときに見せている状態 */
    private suspend fun PullsApi.lastStatuses(vararg ids: String) =
        buildMap { statuses(ids.asList(), known = emptySet(), onRead = ::putAll) }

    private fun page(
        vararg items: String,
        next: String? = null,
        error: String? = null,
    ): String {
        val errors = error?.let { """, "errors": [{"message": "$it"}]""" }.orEmpty()
        return """{"data": {"search": ${found(*items, next = next)}}$errors}"""
    }

    private fun item(
        id: String,
        hasMoreThreads: Boolean = false,
    ) = """{
          "id": "$id", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "author": {"__typename": "User", "login": "toga4", "avatarUrl": "https://example.com/a.png"},
          "reviewRequests": ${nodes("""{"requestedReviewer": {"__typename": "User", "login": "hana-k"}}""")},
          "latestOpinionatedReviews": null,
          "reviewThreads": ${
        nodes(
            """{"isResolved": true}""",
            """{"isResolved": false}""",
            next = "cursor-1".takeIf { hasMoreThreads },
        )
    }
        }"""

    private fun commit(
        check: String,
        next: String? = null,
    ) = """{"commit": {"statusCheckRollup": {"contexts": ${nodes(check, next = next)}}}}"""

    private fun check(
        name: String,
        conclusion: String,
    ) = """{"__typename": "CheckRun", "name": "$name", "status": "COMPLETED", "conclusion": "$conclusion"}"""
}
