package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** PR に含まれないコミットの、CI の結果を読む */
class CommitChecksTest {
    private val requests = mutableListOf<String>()

    /** チェックが多くても、2 ページ目から同じ項目を読む */
    @Test
    fun readsEveryCheck() =
        runTest {
            val first = (1..100).map { job("pass-$it") }.toTypedArray()
            val next = nodes(job("lint", "FAILURE", jobId = 11, runId = 22))
            val api =
                api { request ->
                    if ("\$after" in request) {
                        """{"data": {"node": {"id": "commit-1", "statusCheckRollup": {"contexts": $next}}}}"""
                    } else {
                        commitChecksResponse(*first, next = "cursor-1")
                    }
                }

            val (isMine, checks) = api.load(CommitSubject)

            assertEquals("7be20d1", checks.sha)
            assertEquals(100, checks.passed.size)
            assertEquals(CheckSource.ActionsJob(11, 22), checks.failed.single().source)
            assertTrue(requests.all { "databaseId" in it && "completedAt" in it }, "$requests")
            assertEquals(false, isMine)
        }

    @Test
    fun failsWhenCommitIsMissing() =
        runTest {
            val api = api { """{"data": {"repository": {"object": null}}}""" }

            assertFailsWith<GitHubException.Refused> { api.load(CommitSubject) }
            assertEquals(emptyMap(), api.previousDurations(CommitSubject))
        }

    /** ベースブランチが無いため、1 つ目の親でかかった時間を使う */
    @Test
    fun readsDurationsOfParent() =
        runTest {
            val api = api { parentChecksResponse(job("test", completedAt = "2026-01-01T00:02:00Z")) }

            assertEquals(
                mapOf<Pair<String?, String>, Duration>(("CI" to "test") to 120.seconds),
                api.previousDurations(CommitSubject),
            )
        }

    @Test
    fun readsEveryChangedPath() =
        runTest {
            fun files(range: IntRange) = """{"files": [${range.joinToString { """{"filename": "$it.kt"}""" }}]}"""
            val api = api { request -> if ("page=2" in request) files(101..101) else files(1..100) }

            assertEquals((1..101).map { "$it.kt" }, api.changedPaths(CommitSubject))
        }

    /** [answer] に、問い合わせの文か、REST API の URL を渡す */
    private suspend fun api(answer: (String) -> String): ChecksApi {
        val (client, _) =
            fakeRestGitHub { request, body ->
                val sent = body.ifEmpty { request.url.toString() }
                requests += sent
                respond(answer(sent))
            }
        return ChecksApi(client, CauseApi(client))
    }
}
