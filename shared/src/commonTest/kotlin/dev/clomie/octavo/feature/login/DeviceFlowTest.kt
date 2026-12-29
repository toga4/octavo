package dev.clomie.octavo.feature.login

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.OAuthClient
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceFlowTest {
    @Test
    fun requestsCodeWithScopes() =
        runTest {
            val engine = testEngine { respond(CODE) }

            val code = DeviceFlow(OAuthClient(engine, "client-1")).requestCode()

            val request = engine.requestHistory.single()
            val form = assertIs<FormDataContent>(request.body).formData
            assertEquals("ABCD-1234", code.userCode)
            assertEquals("https://github.com/login/device/code", request.url.toString())
            assertEquals("client-1", form["client_id"])
            assertEquals("repo read:org user:follow project read:packages", form["scope"])
        }

    /** 普段は頼まない許可は、要るときにだけ足す */
    @Test
    fun requestsExtraScope() =
        runTest {
            val engine = testEngine { respond(CODE) }

            val _ = DeviceFlow(OAuthClient(engine, "client-1")).requestCode("workflow")

            val form = assertIs<FormDataContent>(engine.requestHistory.single().body).formData
            assertEquals("repo read:org user:follow project read:packages workflow", form["scope"])
        }

    @Test
    fun waitsUntilUserApproves() =
        runTest {
            val answer =
                await(
                    { respond("""{"error":"authorization_pending"}""") },
                    { respond("""{"error":"slow_down","interval":10}""") },
                    { respond("""{"access_token":"token-1","expires_in":28800,"refresh_token":"refresh-1"}""") },
                )

            val credentials = assertIs<DeviceFlow.Answer.Approved>(answer).credentials
            assertEquals("token-1", credentials.token)
            assertEquals("refresh-1", credentials.refreshToken)
            assertEquals((5 + 5 + 10) * 1000L, currentTime)
        }

    @Test
    fun keepsWaitingThroughTemporaryFailures() =
        runTest {
            val answer =
                await(
                    { throw IOException("unreachable") },
                    { respondError(HttpStatusCode.BadGateway) },
                    { respondError(HttpStatusCode.TooManyRequests) },
                    { respond("""{"access_token":"token-1"}""") },
                )

            assertIs<DeviceFlow.Answer.Approved>(answer)
        }

    @Test
    fun failsWhenGitHubRefuses() =
        runTest {
            val error =
                assertFailsWith<GitHubException.Refused> {
                    await({ respond("""{"error":"device_flow_disabled","error_description":"Device Flow is off"}""") })
                }
            assertEquals("Device Flow is off", error.message)
            assertFailsWith<GitHubException.BadStatus> { await({ respondError(HttpStatusCode.NotFound) }) }
        }

    @Test
    fun stopsWhenUserDenies() =
        runTest {
            assertIs<DeviceFlow.Answer.Denied>(await({ respond("""{"error":"access_denied"}""") }))
        }

    @Test
    fun stopsWhenCodeExpires() =
        runTest {
            assertIs<DeviceFlow.Answer.Expired>(await({ respond("""{"error":"expired_token"}""") }))
        }

    /** コードを受け取った後、GitHub が [answers] を順に返したときの結果 */
    private suspend fun TestScope.await(vararg answers: MockRequestHandler): DeviceFlow.Answer {
        val handlers = ArrayDeque(answers.toList())
        val engine =
            testEngine { request ->
                if (request.url.encodedPath == "/login/device/code") respond(CODE) else handlers.removeFirst()(request)
            }
        engine.config.dispatcher = StandardTestDispatcher(testScheduler)
        val flow = DeviceFlow(OAuthClient(engine, "client-1"))
        return flow.awaitAnswer(flow.requestCode())
    }

    private companion object {
        const val CODE =
            """{"device_code":"device-1","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","expires_in":899,"interval":5}"""
    }
}
