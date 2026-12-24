package dev.clomie.octavo.feature.login

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.Session
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private val store = FakeTokenStore()
    private val session = Session(store)
    private var codeStatus = HttpStatusCode.OK
    private var answer = """{"access_token":"token-1"}"""

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun signsInAfterApproval() =
        runTest {
            val viewModel = viewModel()

            assertEquals("ABCD-1234", viewModel.first<LoginUiState.Waiting>().userCode)
            session.state.first { it is Session.State.SignedIn }
            assertEquals("token-1", store.token)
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

            assertEquals("拒否された", viewModel().first<LoginUiState.Failed>().reason)
        }

    @Test
    fun reportsWhenTokenCannotBeSaved() =
        runTest {
            store.isBroken = true

            assertEquals("ログインを保存できない", viewModel().first<LoginUiState.Failed>().reason)
            assertNull(store.token)
        }

    private suspend inline fun <reified T : LoginUiState> LoginViewModel.first(): T = assertIs(state.first { it is T })

    private fun viewModel(): LoginViewModel {
        val engine =
            MockEngine { request ->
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
        return LoginViewModel(DeviceFlow(engine, "client-1"), session)
    }
}
