package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitHubClientTest {
    private val store = FakeTokenStore("token-1")
    private val session = Session(store)

    @Test
    fun sendsQueryAsSignedInUser() =
        runTest {
            val engine = engine { respond("""{"data":{"viewer":{"login":"octo"}}}""") }

            val data = client(engine).graphql<ViewerData>("query") { put("first", 3) }.complete()

            val request = engine.requestHistory.single()
            val body = engine.sentBody()
            assertEquals("octo", data.viewer?.login)
            assertEquals("https://api.github.com/graphql", request.url.toString())
            assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
            assertEquals("query", body.getValue("query").jsonPrimitive.content)
            assertEquals(
                "3",
                body
                    .getValue("variables")
                    .jsonObject
                    .getValue("first")
                    .jsonPrimitive.content,
            )
        }

    @Test
    fun returnsReadablePartWithErrors() =
        runTest {
            val client = client(engine { respond("""{"data":{"viewer":null},"errors":[{"message":"no access"}]}""") })

            val response = client.graphql<ViewerData>("query")

            assertNull(response.readable.viewer)
            assertEquals("no access", response.error)
            assertFailsWith<GitHubException.Refused> { response.complete() }
        }

    @Test
    fun reportsReasonWhenRequiredFieldIsMissing() =
        runTest {
            val client = client(engine { respond("""{"data":{"viewer":null},"errors":[{"message":"no access"}]}""") })

            val error = assertFailsWith<GitHubException.Refused> { client.graphql<RequiredViewerData>("query") }

            assertEquals("no access", error.message)
        }

    @Test
    fun sendsMutationWithInput() =
        runTest {
            val engine = engine { respond("""{"data":{"closePullRequest":{"clientMutationId":null}}}""") }

            client(engine).mutate("closePullRequest") { put("pullRequestId", "pull-1") }

            val body = engine.sentBody()
            assertEquals(
                "mutation(\$input: ClosePullRequestInput!) { closePullRequest(input: \$input) { clientMutationId } }",
                body.getValue("query").jsonPrimitive.content,
            )
            assertEquals("""{"input":{"pullRequestId":"pull-1"}}""", body.getValue("variables").toString())
        }

    @Test
    fun reportsReasonWhenMutationIsRefused() =
        runTest {
            for (data in listOf("""{"closePullRequest":null}""", "null")) {
                val client = client(engine { respond("""{"data":$data,"errors":[{"message":"no access"}]}""") })

                val error = assertFailsWith<GitHubException.Refused> { client.mutate("closePullRequest") {} }

                assertEquals("no access", error.message)
            }
        }

    @Test
    fun signsOutWhenTokenIsRevoked() =
        runTest {
            val client = client(engine { respond("""{"message":"Bad credentials"}""", HttpStatusCode.Unauthorized) })

            assertFailsWith<GitHubException.SignedOut> { client.graphql<ViewerData>("query") }

            assertIs<Session.State.SignedOut>(session.state.value)
            assertNull(store.token)
        }

    @Test
    fun keepsNewTokenWhenOldOneIsRevoked() =
        runTest {
            val client =
                client(
                    engine {
                        session.signIn("token-2")
                        respond("""{"message":"Bad credentials"}""", HttpStatusCode.Unauthorized)
                    },
                )

            assertFailsWith<GitHubException.SignedOut> { client.graphql<ViewerData>("query") }

            assertEquals("token-2", assertIs<Session.State.SignedIn>(session.state.value).token)
            assertEquals("token-2", store.token)
        }

    @Test
    fun reportsMessageFromGitHub() =
        runTest {
            val client = client(engine { respond("""{"message":"rate limited"}""", HttpStatusCode.Forbidden) })

            val error = assertFailsWith<GitHubException.BadStatus> { client.graphql<ViewerData>("query") }

            assertEquals(403, error.status)
            assertEquals("rate limited", error.message)
        }

    @Test
    fun reportsUnreadableResponse() =
        runTest {
            for (response in listOf("<html>", "[]", "{}", """{"data":{}}""")) {
                val client = client(engine { respond(response) })

                assertFailsWith<GitHubException.Unreadable>(response) { client.graphql<ViewerData>("query") }
            }
        }

    @Test
    fun reportsOffline() =
        runTest {
            val client = client(engine { throw IOException("unreachable") })

            assertFailsWith<GitHubException.Offline> { client.graphql<ViewerData>("query") }
        }

    @Test
    fun limitsConcurrentRequests() =
        runTest {
            val started = Channel<Unit>(Channel.UNLIMITED)
            val release = CompletableDeferred<Unit>()
            val inFlight = Mutex()
            var current = 0
            var peak = 0
            val client =
                client(
                    engine {
                        inFlight.withLock {
                            current++
                            peak = maxOf(peak, current)
                        }
                        started.send(Unit)
                        release.await()
                        inFlight.withLock { current-- }
                        respond("""{"data":{"viewer":{"login":"octo"}}}""")
                    },
                )

            val requests = (1..REQUESTS).map { async { client.graphql<ViewerData>("query") } }
            repeat(MAX_CONCURRENT) { started.receive() }
            // 上限を超える要求は、先の要求が終わるまで送らない
            waitInRealTime(100)
            assertTrue(started.tryReceive().isFailure, "上限を超えて同時に送った")
            release.complete(Unit)
            requests.awaitAll()

            assertEquals(MAX_CONCURRENT, peak)
        }

    /** 別のスレッドで動く MockEngine の応答を待つために、仮想の時計ではなく実際の時間を進める */
    private suspend fun waitInRealTime(
        millis: Long,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) = withContext(dispatcher) { delay(millis) }

    private suspend fun MockEngine.sentBody(): JsonObject {
        val body = requestHistory.single().body
        return GitHubJson.parseToJsonElement(body.toByteArray().decodeToString()).jsonObject
    }

    private fun engine(handler: MockRequestHandler) = MockEngine(handler)

    private suspend fun client(engine: MockEngine): GitHubClient {
        session.restore()
        return GitHubClient(engine, session)
    }

    private companion object {
        const val REQUESTS = 12
        const val MAX_CONCURRENT = 5
    }

    @Serializable
    private class ViewerData(
        val viewer: Viewer?,
    )

    @Serializable
    private class RequiredViewerData(
        val viewer: Viewer,
    )

    @Serializable
    private class Viewer(
        val login: String,
    )
}
