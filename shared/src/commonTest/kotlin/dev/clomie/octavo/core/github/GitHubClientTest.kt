package dev.clomie.octavo.core.github

import dev.clomie.octavo.FakeTokenStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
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

    private suspend fun MockEngine.sentBody(): JsonObject {
        val body = requestHistory.single().body
        return GitHubJson.parseToJsonElement(body.toByteArray().decodeToString()).jsonObject
    }

    private fun engine(handler: MockRequestHandler) = MockEngine(handler)

    private suspend fun client(engine: MockEngine): GitHubClient {
        session.restore()
        return GitHubClient(engine, session)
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
