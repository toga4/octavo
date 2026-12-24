package dev.clomie.octavo.feature.login

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceFlowTest {
    @Test
    fun requestsCodeWithScopes() =
        runTest {
            val engine = MockEngine { respond(CODE) }

            val code = DeviceFlow(engine, "client-1").requestCode()

            val request = engine.requestHistory.single()
            val form = assertIs<FormDataContent>(request.body).formData
            assertEquals("ABCD-1234", code.userCode)
            assertEquals("https://github.com/login/device/code", request.url.toString())
            assertEquals("client-1", form["client_id"])
            assertEquals("repo read:org", form["scope"])
        }

    @Test
    fun waitsUntilUserApproves() =
        runTest {
            val answer =
                await(
                    """{"error":"authorization_pending"}""",
                    // 通信できない間も待ち続ける
                    null,
                    """{"error":"slow_down","interval":10}""",
                    """{"access_token":"token-1","token_type":"bearer","scope":"repo"}""",
                )

            assertEquals("token-1", assertIs<DeviceFlow.Answer.Approved>(answer).token)
            assertEquals((5 + 5 + 5 + 10) * 1000L, currentTime)
        }

    @Test
    fun stopsWhenUserDenies() =
        runTest {
            assertIs<DeviceFlow.Answer.Denied>(await("""{"error":"access_denied"}"""))
        }

    @Test
    fun stopsWhenCodeExpires() =
        runTest {
            assertIs<DeviceFlow.Answer.Expired>(await("""{"error":"expired_token"}"""))
        }

    /** コードを受け取った後、GitHub が [answers] を順に返したときの結果。null は通信の失敗 */
    private suspend fun TestScope.await(vararg answers: String?): DeviceFlow.Answer {
        val responses = ArrayDeque(listOf<String?>(CODE) + answers)
        val engine = MockEngine { respond(responses.removeFirst() ?: throw IOException("unreachable")) }
        engine.config.dispatcher = StandardTestDispatcher(testScheduler)
        val flow = DeviceFlow(engine, "client-1")
        return flow.awaitAnswer(flow.requestCode())
    }

    private companion object {
        const val CODE =
            """{"device_code":"device-1","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","expires_in":899,"interval":5}"""
    }
}
