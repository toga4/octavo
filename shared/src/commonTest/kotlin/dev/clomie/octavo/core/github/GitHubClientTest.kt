package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.status
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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

@OptIn(ExperimentalCoroutinesApi::class)
class GitHubClientTest {
    private val store = FakeTokenStore("token-1")
    private val session = fakeSession(store)

    @Test
    fun sendsQueryAsSignedInUser() =
        runTest {
            val engine = engine { respond("""{"data":{"viewer":{"login":"octo"}}}""") }

            val data = client(engine).graphql<ViewerData>(VIEWER_QUERY) { put("first", 3) }.complete()

            val request = engine.requestHistory.single()
            val body = engine.sentBody()
            assertEquals("octo", data.viewer?.login)
            assertEquals("https://api.github.com/graphql", request.url.toString())
            assertEquals("Bearer token-1", request.headers[HttpHeaders.Authorization])
            assertEquals(VIEWER_QUERY, body.getValue("query").jsonPrimitive.content)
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

            val response = client.graphql<ViewerData>(VIEWER_QUERY)

            assertNull(response.readable.viewer)
            assertEquals("no access", response.error)
            assertFailsWith<GitHubException.Refused> { response.complete() }
        }

    @Test
    fun reportsReasonWhenRequiredFieldIsMissing() =
        runTest {
            val client = client(engine { respond("""{"data":{"viewer":null},"errors":[{"message":"no access"}]}""") })

            val error = assertFailsWith<GitHubException.Refused> { client.graphql<RequiredViewerData>(VIEWER_QUERY) }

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

                val error =
                    assertFailsWith<GitHubException.Refused> {
                        client.mutate("closePullRequest") { put("pullRequestId", "pull-1") }
                    }

                assertEquals("no access", error.message)
            }
        }

    /** 権限が足りないと、GitHub は `data` を返さない。許可を足してもらってから、同じ変更を送り直す */
    @Test
    fun sendsMutationAgainAfterAddingScopes() =
        runTest {
            val engine =
                engine { request ->
                    val sent = request.headers[HttpHeaders.Authorization]
                    respond(if (sent == "Bearer token-2") """{"data": {"followUser": {}}}""" else MISSING_SCOPE)
                }
            val client = client(engine)

            val change = async { client.mutate("followUser") { put("userId", "U_1") } }
            session.state.first { it is Session.State.SignedIn && it.needsScopes }
            session.signIn(Credentials("token-2"))
            change.await()

            assertEquals(2, engine.requestHistory.size)
        }

    /** 読み取りでは、利用者が開いた画面のように、頼んでよいときだけ許可を足すように頼む */
    @Test
    fun asksScopesOnlyWhenTold() =
        runTest {
            val engine =
                engine { request ->
                    val sent = request.headers[HttpHeaders.Authorization]
                    respond(if (sent == "Bearer token-2") VIEWER else MISSING_SCOPE)
                }
            val client = client(engine)

            val _ = assertFailsWith<GitHubException.MissingScope> { client.graphql<ViewerData>(VIEWER_QUERY) }
            assertEquals(false, assertIs<Session.State.SignedIn>(session.state.value).needsScopes)

            val read = async { client.askingScopes { client.graphql<ViewerData>(VIEWER_QUERY).complete() } }
            session.state.first { it is Session.State.SignedIn && it.needsScopes }
            session.signIn(Credentials("token-2"))
            assertEquals("toga4", read.await().viewer?.login)
        }

    /** 許可を足さなければ、送り直さずに失敗にする */
    @Test
    fun failsMutationWithoutNewScopes() =
        runTest {
            val engine = engine { respond(MISSING_SCOPE) }
            val client = client(engine)

            val change = async { runCatching { client.mutate("followUser") { put("userId", "U_1") } } }
            session.state.first { it is Session.State.SignedIn && it.needsScopes }
            session.keepScopes()

            assertIs<GitHubException.MissingScope>(change.await().exceptionOrNull())
            assertEquals(1, engine.requestHistory.size)
        }

    @Test
    fun signsOutWhenTokenIsRevoked() =
        runTest {
            val client = client(engine { respond("""{"message":"Bad credentials"}""", HttpStatusCode.Unauthorized) })

            assertFailsWith<GitHubException.SignedOut> { client.graphql<ViewerData>(VIEWER_QUERY) }

            assertEquals(Session.State.SignedOut(SignOutCause.Rejected), session.state.value)
            assertNull(store.token)
        }

    /** GitHub の不調で 1 回だけ拒まれても、認証をやり直させない */
    @Test
    fun keepsSignedInWhenGitHubRejectsTemporarily() =
        runTest {
            for (rejections in 1..2) {
                val sent = mutableListOf<String>()
                val client =
                    client(
                        engine { request ->
                            sent += request.url.encodedPath
                            when {
                                sent.size <= rejections -> status(HttpStatusCode.Unauthorized, "Bad credentials")
                                request.url.encodedPath == "/rate_limit" -> respond("{}")
                                else -> respond("""{"data":{"viewer":{"login":"toga4"}}}""")
                            }
                        },
                    )

                val viewer = client.graphql<ViewerData>(VIEWER_QUERY).complete().viewer

                assertEquals("toga4", viewer?.login)
                assertEquals(listOf("/graphql") + List(rejections) { "/rate_limit" } + "/graphql", sent)
                assertIs<Session.State.SignedIn>(session.state.value)
            }
        }

    /** トークンが有効なのに、ある API だけが拒み続けるときは、その API の失敗として見せる */
    @Test
    fun reportsRejectionOfSingleApi() =
        runTest {
            val client =
                client(
                    engine { request ->
                        if (request.url.encodedPath == "/rate_limit") {
                            respond("{}")
                        } else {
                            status(HttpStatusCode.Unauthorized, "Requires authentication")
                        }
                    },
                )

            val error = assertFailsWith<GitHubException.BadStatus> { client.graphql<ViewerData>(VIEWER_QUERY) }

            assertEquals("Requires authentication", error.message)
            assertIs<Session.State.SignedIn>(session.state.value)
        }

    /** 送っている間に別のトークンでログインしていたら、そのトークンで送り直す */
    @Test
    fun usesNewTokenWhenOldOneIsRevoked() =
        runTest {
            val client =
                client(
                    engine { request ->
                        val sent = request.headers[HttpHeaders.Authorization]
                        if (sent == "Bearer token-2") return@engine respond(VIEWER)
                        session.signIn(Credentials("token-2"))
                        status(HttpStatusCode.Unauthorized, "Bad credentials")
                    },
                )

            assertEquals(
                "toga4",
                client
                    .graphql<ViewerData>(VIEWER_QUERY)
                    .complete()
                    .viewer
                    ?.login,
            )

            assertEquals("token-2", assertIs<Session.State.SignedIn>(session.state.value).token)
            assertEquals("token-2", store.credentials?.token)
        }

    /** 期限が切れた後に開くと、いくつもの要求が同時に拒まれる。更新用のトークンは 1 回しか使えない */
    @Test
    fun renewsExpiredTokenOnce() =
        runTest {
            val refreshed = mutableListOf<String>()
            val session =
                Session(FakeTokenStore("""{"token":"token-1","refreshToken":"refresh-1"}""")) {
                    refreshed += it
                    delay(100)
                    Credentials("token-2", "refresh-2")
                }
            session.restore()
            val engine =
                engine { request ->
                    when (request.headers[HttpHeaders.Authorization]) {
                        "Bearer token-2" -> respond(VIEWER)
                        else -> status(HttpStatusCode.Unauthorized, "Bad credentials")
                    }
                }
            val client = GitHubClient(engine, session)

            val viewers =
                List(3) {
                    async {
                        client
                            .graphql<ViewerData>(VIEWER_QUERY)
                            .complete()
                            .viewer
                            ?.login
                    }
                }

            assertEquals(List(3) { "toga4" }, viewers.awaitAll())
            assertEquals(listOf("refresh-1"), refreshed)
            assertEquals(6, engine.requestHistory.size)
        }

    /** 更新用のトークンも使えなくなっていたら、ログインし直してもらう */
    @Test
    fun signsOutWhenTokenCannotBeRenewed() =
        runTest {
            val session = Session(FakeTokenStore("""{"token":"token-1","refreshToken":"refresh-1"}""")) { null }
            session.restore()
            val client = GitHubClient(engine { status(HttpStatusCode.Unauthorized, "Bad credentials") }, session)

            assertFailsWith<GitHubException.SignedOut> { client.graphql<ViewerData>(VIEWER_QUERY) }

            assertEquals(Session.State.SignedOut(SignOutCause.Rejected), session.state.value)
        }

    @Test
    fun reportsMessageFromGitHub() =
        runTest {
            val client = client(engine { respond("""{"message":"rate limited"}""", HttpStatusCode.Forbidden) })

            val error = assertFailsWith<GitHubException.BadStatus> { client.graphql<ViewerData>(VIEWER_QUERY) }

            assertEquals(403, error.status)
            assertEquals("rate limited", error.message)
        }

    @Test
    fun reportsUnreadableResponse() =
        runTest {
            for (response in listOf("<html>", "[]", "{}", """{"data":{}}""")) {
                val client = client(engine { respond(response) })

                assertFailsWith<GitHubException.Unreadable>(response) { client.graphql<ViewerData>(VIEWER_QUERY) }
            }
        }

    @Test
    fun reportsOffline() =
        runTest {
            val client = client(engine { throw IOException("unreachable") })

            assertFailsWith<GitHubException.Offline> { client.graphql<ViewerData>(VIEWER_QUERY) }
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

            val requests =
                (1..GitHubClient.MAX_CONCURRENT_REQUESTS * 2).map { async { client.graphql<ViewerData>(VIEWER_QUERY) } }
            repeat(GitHubClient.MAX_CONCURRENT_REQUESTS) { started.receive() }
            // 上限を超える要求は、先の要求が終わるまで送らない
            runCurrent()
            assertTrue(started.tryReceive().isFailure, "上限を超えて同時に送った")
            release.complete(Unit)
            requests.awaitAll()

            assertEquals(GitHubClient.MAX_CONCURRENT_REQUESTS, peak)
        }

    private suspend fun MockEngine.sentBody(): JsonObject {
        val body = requestHistory.single().body
        return GitHubJson.parseToJsonElement(body.toByteArray().decodeToString()).jsonObject
    }

    private suspend fun engine(handler: MockRequestHandler) = testEngine(handler)

    private suspend fun client(engine: MockEngine): GitHubClient {
        session.restore()
        return GitHubClient(engine, session)
    }

    private companion object {
        const val VIEWER_QUERY = "{ viewer { login } }"
        const val MISSING_SCOPE =
            """{"errors": [{"type": "INSUFFICIENT_SCOPES", "message": "user:follow is required"}]}"""
        const val VIEWER = """{"data": {"viewer": {"login": "toga4"}}}"""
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
