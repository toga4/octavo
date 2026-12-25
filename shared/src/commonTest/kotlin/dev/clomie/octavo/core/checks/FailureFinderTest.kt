package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class FailureFinderTest {
    private var checks =
        checksResponse(job("lint", "FAILURE", jobId = 11), job("docs", "FAILURE", jobId = 12), job("ok"))
    private val requests = mutableListOf<String>()
    private var found: List<FailedCheck>? = null

    /** 通信に失敗する要求のパスの終わり */
    private var unreachable: String? = null

    @Test
    fun readsCauseOfEveryFailure() =
        runTest {
            finder().find()
            advanceUntilIdle()

            assertEquals(
                listOf("docs" to listOf("誤り 12"), "lint" to listOf("誤り 11")),
                found?.map { it.name to it.excerpt },
            )
            assertEquals(listOf("a.kt" to 12, "a.kt" to 11), found?.map { it.path to it.line })
            // PR が変更したファイルは、原因の数によらず 1 回だけ読む
            assertEquals(1, requests.count { it == "files" })
        }

    @Test
    fun handsNameAndLogWhenCauseCannotBeRead() =
        runTest {
            unreachable = "/11/annotations"
            finder().find()
            advanceUntilIdle()

            val lint = found!!.single { it.name == "lint" }
            assertEquals(emptyList(), lint.excerpt)
            assertEquals("https://github.com/toga4/octavo/actions/runs/5000/job/11", lint.url)
            assertEquals(listOf("誤り 12"), found!!.single { it.name == "docs" }.excerpt)
        }

    @Test
    fun findsNothingWhenChecksCannotBeRead() =
        runTest {
            unreachable = "/graphql"
            finder().find()
            advanceUntilIdle()

            assertEquals(emptyList(), found)
        }

    @Test
    fun limitsCausesToRead() =
        runTest {
            checks = checksResponse(*(1..15).map { job("job $it", "FAILURE", jobId = it.toLong()) }.toTypedArray())
            finder().find()
            advanceUntilIdle()

            assertEquals(15, found?.size)
            assertEquals(10, requests.count { it.endsWith("/annotations") })
        }

    private suspend fun TestScope.finder(): FailureFinder {
        val gitHub =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                if (unreachable?.let(path::endsWith) == true) throw IOException("接続できない")
                val job = Job.find(path)?.groupValues?.get(1)
                requests += if ("files(first" in body) "files" else path
                when {
                    job != null -> respond(annotation(job))
                    "files(first" in body -> respond(FILES)
                    path == "/graphql" -> respond(checks)
                    else -> status(HttpStatusCode.NotFound, "Not Found")
                }
            }.first
        return FailureFinder(ChecksPull, ChecksApi(gitHub, CauseApi(gitHub, testDispatcher())), scope = this) {
            found = it
        }
    }

    private fun annotation(line: String) =
        """[{"path": "a.kt", "start_line": $line, "annotation_level": "failure", "message": "誤り $line"}]"""

    private companion object {
        val Job = Regex("""/check-runs/(\d+)/annotations$""")
        const val FILES =
            """{"data": {"repository": {"pullRequest": {"files":
            {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "a.kt"}]}}}}}"""
    }
}
