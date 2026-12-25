package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 応答の形は、GitHub の実際の応答に合わせている */
class MergeApiTest {
    private val requests = mutableListOf<String>()
    private val accepted = HttpStatusCode.Accepted to answer("pending", "Merge request enqueued.", uuid = "request-1")

    @Test
    fun waitsUntilMerged() =
        runTest {
            merge(accepted, "pending" to "Merge request enqueued.", "merged" to "Pull request was merged.")

            assertEquals(
                listOf(
                    "PUT $PATH {\"sha\":\"head-1\",\"merge_method\":\"squash\",\"bypass_rules\":false}",
                    "GET $PATH/request-1 ",
                    "GET $PATH/request-1 ",
                ),
                requests,
            )
        }

    @Test
    fun asksToBypassOnlyWhenTold() =
        runTest {
            merge(accepted, "merged" to "Pull request was merged.", bypassesRules = true)

            assertEquals(
                "PUT $PATH {\"sha\":\"head-1\",\"merge_method\":\"squash\",\"bypass_rules\":true}",
                requests.first(),
            )
        }

    /** 方法は queue が決めるため、送らない */
    @Test
    fun entersQueue() =
        runTest {
            merge(accepted, "enqueued" to "Pull request was added to the merge queue.", method = null)

            assertEquals("PUT $PATH {\"sha\":\"head-1\",\"bypass_rules\":false}", requests.first())
        }

    @Test
    fun finishesWhenAlreadyMerged() =
        runTest {
            merge(HttpStatusCode.OK to answer("merged", "Pull request is already merged."))

            assertEquals(1, requests.size)
        }

    /** 前の依頼が残っていれば、その結果を待つ */
    @Test
    fun followsEarlierRequest() =
        runTest {
            merge(
                HttpStatusCode.Conflict to
                    answer("pending", "A merge request already exists for this pull request.", uuid = "request-0"),
                "merged" to "Pull request was merged.",
            )

            assertEquals("GET $PATH/request-0 ", requests.last())
        }

    @Test
    fun reportsReasonFromGitHub() =
        runTest {
            val error =
                assertFailsWith<GitHubException.Refused> {
                    merge(
                        accepted,
                        "failed" to """Repository rule violations found\n\nCannot update this protected ref.\n\n""",
                    )
                }

            assertEquals("Repository rule violations found\n\nCannot update this protected ref.", error.message)
        }

    @Test
    fun reportsReasonWhenRequestIsRefused() =
        runTest {
            val error =
                assertFailsWith<GitHubException.BadStatus> {
                    merge(HttpStatusCode.BadRequest to answer("failed", "Pull request head branch was modified."))
                }

            assertEquals("Pull request head branch was modified.", error.message)
        }

    /** 結果が出なければ、いつまでも待たない */
    @Test
    fun givesUpWaiting() =
        runTest {
            assertFailsWith<GitHubException.Unfinished> { merge(accepted, "pending" to "Merge request enqueued.") }
        }

    /** [first] で依頼に答え、[results] で結果の問い合わせに順に答える。最後の結果は、何度でも返す */
    private suspend fun merge(
        first: Pair<HttpStatusCode, String>,
        vararg results: Pair<String, String>,
        bypassesRules: Boolean = false,
        method: MergeMethod? = MergeMethod.Squash,
    ) {
        val rest = results.toMutableList()
        val (gitHub) =
            fakeRestGitHub { request, body ->
                requests += "${request.method.value} ${request.url.encodedPath} $body"
                if (request.method == HttpMethod.Put) {
                    respond(first.second, first.first)
                } else {
                    val (status, message) = if (rest.size > 1) rest.removeAt(0) else rest.single()
                    respond(answer(status, message))
                }
            }
        gitHub.merge(PullRequestRef("toga4", "octavo", 42), "head-1", method, bypassesRules)
    }

    private fun answer(
        status: String,
        message: String,
        uuid: String? = null,
    ) = """{"status": "$status", "details": {"message": "$message"${uuid?.let { ""","uuid": "$it"""" }.orEmpty()}}}"""

    private companion object {
        const val PATH = "/repos/toga4/octavo/pulls/42/merge-async"
    }
}
