package dev.clomie.octavo.core.github

import dev.clomie.octavo.BLOB_HOST
import dev.clomie.octavo.BLOB_URL
import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.redirectToBlob
import dev.clomie.octavo.serveFile
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitHubDownloadTest {
    private val session = fakeSession(FakeTokenStore("token-1"))

    @Test
    fun readsOnlyEndOfLargeFile() =
        runTest {
            val engine = engineServing(numbered(100))

            val tail = client(engine).downloadTail("repos", "o", "r", "actions", "jobs", "7", "logs", maxBytes = 44)

            // 1 行は 9 バイトで、後ろの 44 バイトは `ine 096` の途中から始まる。その行は捨てる
            assertEquals("line 097\nline 098\nline 099\nline 100\n", tail.text)
            assertTrue(tail.isCut)
            assertEquals(
                listOf("bytes=0-0", "bytes=856-"),
                engine.requestHistory.filter { it.url.host == BLOB_HOST }.map { it.headers[HttpHeaders.Range] },
            )
        }

    @Test
    fun sendsSignedUrlOfRedirectTargetAsGitHubWroteIt() =
        runTest {
            val engine = engineServing(numbered(10))

            val _ = client(engine).downloadTail("logs", maxBytes = 1000)

            // 署名の `%2F`・`%2B`・`%3D`・`%3A` を、ktor が `/`・`+` などへ書き換えると、署名が合わなくなる
            val sent = engine.requestHistory.filter { it.url.host == BLOB_HOST }.map { it.url.toString() }
            assertEquals(listOf(BLOB_URL, BLOB_URL), sent)
        }

    @Test
    fun followsMovedRepositoryWithTokenBeforeLeavingGitHub() =
        runTest {
            val engine =
                testEngine { request ->
                    when {
                        request.url.encodedPath == "/repos/old/name/actions/jobs/7/logs" -> {
                            respond(
                                "",
                                HttpStatusCode.MovedPermanently,
                                headersOf(
                                    HttpHeaders.Location,
                                    "https://api.github.com/repositories/1/actions/jobs/7/logs",
                                ),
                            )
                        }

                        request.url.host == API_HOST -> {
                            redirectToBlob()
                        }

                        else -> {
                            serveFile(request, "a\nb\n".encodeToByteArray())
                        }
                    }
                }

            val text =
                client(engine)
                    .downloadTail("repos", "old", "name", "actions", "jobs", "7", "logs", maxBytes = 100)
                    .text

            assertEquals("a\nb\n", text)
            val (api, targets) = engine.requestHistory.partition { it.url.host == API_HOST }
            assertEquals(
                listOf("/repos/old/name/actions/jobs/7/logs", "/repositories/1/actions/jobs/7/logs"),
                api.map { it.url.encodedPath },
            )
            assertTrue(api.all { it.headers[HttpHeaders.Authorization] == "Bearer token-1" })
            assertTrue(targets.all { it.headers[HttpHeaders.Authorization] == null })
        }

    @Test
    fun readsWholeSmallFileWithoutBom() =
        runTest {
            val tail = client(engineServing("\uFEFFfirst\nsecond\n")).downloadTail("logs", maxBytes = 1000)

            assertEquals("first\nsecond\n", tail.text)
            assertFalse(tail.isCut)
        }

    @Test
    fun keepsEndWhenServerIgnoresRange() =
        runTest {
            val engine = engineServing(numbered(100), supportsRange = false)

            val tail = client(engine).downloadTail("logs", maxBytes = 44)

            assertEquals("line 097\nline 098\nline 099\nline 100\n", tail.text)
            assertTrue(tail.isCut)
            // 範囲を無視した最初の応答がファイル全体のため、2 回目の要求はしない
            assertEquals(2, engine.requestHistory.size)
        }

    /** 範囲を無視した大きいファイルは、少しずつ読みながら、前の方を捨てる */
    @Test
    fun keepsEndOfLargeFile() =
        runTest {
            val engine = engineServing(numbered(100_000), supportsRange = false)

            val tail = client(engine).downloadTail("logs", maxBytes = 20_000)

            assertTrue(tail.isCut)
            assertTrue(tail.text.length in 19_900..20_000)
            assertEquals(numbered(100_000).takeLast(tail.text.length), tail.text)
        }

    @Test
    fun neverSendsTokenToRedirectTarget() =
        runTest {
            val engine = engineServing("a\nb\n")

            val _ = client(engine).downloadTail("logs", maxBytes = 100)

            val (api, targets) = engine.requestHistory.partition { it.url.host == API_HOST }
            assertEquals(listOf("Bearer token-1"), api.map { it.headers[HttpHeaders.Authorization] })
            assertTrue(targets.isNotEmpty())
            assertTrue(targets.all { it.headers[HttpHeaders.Authorization] == null })
            assertTrue(targets.all { it.headers["X-GitHub-Api-Version"] == null })
        }

    @Test
    fun doesNotSignOutWhenRedirectTargetRejectsRequest() =
        runTest {
            val client =
                client(
                    redirectingEngine { respond("", HttpStatusCode.Unauthorized) },
                )

            val error = assertFailsWith<GitHubException.BadStatus> { client.downloadTail("logs", maxBytes = 100) }

            assertEquals(401, error.status)
            assertIs<Session.State.SignedIn>(session.state.value)
        }

    @Test
    fun failsByStatusNotByContent() =
        runTest {
            val gone = client(testEngine { respond("""{"message": "Logs expired"}""", HttpStatusCode.Gone) })
            val forbidden =
                client(testEngine { respond("""{"message": "Must have admin rights"}""", HttpStatusCode.Forbidden) })
            val blobMissing =
                client(
                    redirectingEngine { respond("<Error>BlobNotFound</Error>", HttpStatusCode.NotFound) },
                )

            val errors =
                listOf(gone, forbidden, blobMissing).map {
                    assertFailsWith<GitHubException.BadStatus> { it.downloadTail("logs", maxBytes = 9) }
                }

            assertEquals(listOf(410, 403, 404), errors.map { it.status })
            assertEquals(listOf("Logs expired", "Must have admin rights"), errors.take(2).map { it.message })
        }

    @Test
    fun hidesSignedUrlFromFailures() =
        runTest {
            val client =
                client(
                    redirectingEngine { throw IOException("timeout [url=$BLOB_URL]") },
                )

            val error = assertFailsWith<GitHubException.Offline> { client.downloadTail("logs", maxBytes = 9) }

            val chain = generateSequence<Throwable>(error) { it.cause }.map { it.message.orEmpty() }.toList()
            assertTrue(chain.none { "SECRET" in it || "sig=" in it || BLOB_HOST in it }, "$chain")
        }

    @Test
    fun rejectsRedirectToInsecureUrl() =
        runTest {
            val client =
                client(
                    testEngine {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://$BLOB_HOST/x"))
                    },
                )

            assertFailsWith<GitHubException.Unreadable> { client.downloadTail("logs", maxBytes = 9) }
        }

    @Test
    fun postsAsSignedInUser() =
        runTest {
            val engine = testEngine { respond("", HttpStatusCode.Created) }

            client(engine).post("repos", "o", "r", "actions", "jobs", "7", "rerun")

            val request = engine.requestHistory.single()
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("https://api.github.com/repos/o/r/actions/jobs/7/rerun", request.url.toString())
            assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
        }

    @Test
    fun postFailsWithReasonFromGitHub() =
        runTest {
            val client =
                client(
                    testEngine {
                        respond("""{"message": "Must have admin rights to Repository."}""", HttpStatusCode.Forbidden)
                    },
                )

            val error =
                assertFailsWith<GitHubException.BadStatus> {
                    client.post("repos", "o", "r", "actions", "jobs", "7", "rerun")
                }

            assertEquals("Must have admin rights to Repository.", error.message)
            assertFalse(error.isTemporary)
            assertNull(error.cause)
        }

    /** API は [BLOB_URL] へ転送し、[BLOB_URL] は範囲の指定に応じて [file] を返す */
    private suspend fun engineServing(
        file: String,
        supportsRange: Boolean = true,
    ) = testEngine { request ->
        if (request.url.host == API_HOST) {
            redirectToBlob()
        } else {
            serveFile(request, file.encodeToByteArray(), supportsRange)
        }
    }

    /** API は [BLOB_URL] へ転送し、転送先は [blob] の応答を返す */
    private suspend fun redirectingEngine(blob: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        testEngine { if (it.url.host == API_HOST) redirectToBlob() else blob(it) }

    private suspend fun client(engine: MockEngine): GitHubClient {
        session.restore()
        return GitHubClient(engine, session)
    }

    /** 1 行が 9 バイトの、[count] 行のファイル */
    private fun numbered(count: Int) = (1..count).joinToString("") { "line ${it.toString().padStart(3, '0')}\n" }

    private companion object {
        const val API_HOST = "api.github.com"
    }
}
