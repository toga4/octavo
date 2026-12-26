package dev.clomie.octavo.core.github

import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class OAuthClientTest {
    @Test
    fun refreshesToken() =
        runTest {
            val engine = testEngine { respond("""{"access_token": "token-2", "refresh_token": "refresh-2"}""") }

            val renewed = OAuthClient(engine, "client-1").refresh("refresh-1")

            assertEquals("token-2", renewed?.token)
            assertEquals("refresh-2", renewed?.refreshToken)
            val request = engine.requestHistory.single()
            val form = assertIs<FormDataContent>(request.body).formData
            assertEquals("https://github.com/login/oauth/access_token", request.url.toString())
            assertEquals("client-1", form["client_id"])
            assertEquals("refresh_token", form["grant_type"])
            assertEquals("refresh-1", form["refresh_token"])
        }

    @Test
    fun returnsNothingForUsedRefreshToken() =
        runTest {
            val engine = testEngine { respond("""{"error": "bad_refresh_token"}""") }

            assertNull(OAuthClient(engine, "client-1").refresh("refresh-1"))
        }

    /** GitHub の不調で、更新用のトークンを使えないと判断しない */
    @Test
    fun failsOnServerError() =
        runTest {
            val engine = testEngine { respondError(HttpStatusCode.BadGateway) }

            assertFailsWith<GitHubException.BadStatus> { OAuthClient(engine, "client-1").refresh("refresh-1") }
        }
}
