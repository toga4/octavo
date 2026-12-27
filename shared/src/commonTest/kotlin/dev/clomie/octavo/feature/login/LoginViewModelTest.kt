package dev.clomie.octavo.feature.login

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.OAuthClient
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class LoginViewModelTest : ViewModelTest() {
    private val store = FakeTokenStore()
    private val session = fakeSession(store)
    private var codeStatus = HttpStatusCode.OK
    private var answer = """{"access_token":"token-1"}"""

    @Test
    fun signsInAfterApproval() =
        runTest {
            val viewModel = viewModel()

            assertEquals("ABCD-1234", viewModel.first<LoginUiState.Waiting>().userCode)
            session.state.first { it is Session.State.SignedIn }
            assertEquals("token-1", store.credentials?.token)
        }

    @Test
    fun retriesAfterFailure() =
        runTest {
            codeStatus = HttpStatusCode.InternalServerError
            val viewModel = viewModel()
            viewModel.first<LoginUiState.Failed>()

            codeStatus = HttpStatusCode.OK
            viewModel.start()

            viewModel.first<LoginUiState.Waiting>()
        }

    @Test
    fun reportsDenial() =
        runTest {
            answer = """{"error":"access_denied"}"""

            assertEquals("Access denied", viewModel().first<LoginUiState.Failed>().reason)
        }

    @Test
    fun reportsWhenTokenCannotBeSaved() =
        runTest {
            store.isBroken = true

            assertEquals("Can't save the sign-in", viewModel().first<LoginUiState.Failed>().reason)
            assertNull(store.token)
        }

    /** [T] の状態になるまで待つ */
    @IgnorableReturnValue
    private suspend inline fun <reified T : LoginUiState> LoginViewModel.first(): T = assertIs(state.first { it is T })

    private suspend fun viewModel(): LoginViewModel {
        val engine =
            testEngine { request ->
                when {
                    request.url.encodedPath != "/login/device/code" -> {
                        respond(answer)
                    }

                    codeStatus != HttpStatusCode.OK -> {
                        respondError(codeStatus)
                    }

                    else -> {
                        respond(
                            """{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","interval":0}""",
                        )
                    }
                }
            }
        return LoginViewModel(DeviceFlow(OAuthClient(engine, "client-1")), session)
    }
}
