package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.ktor.client.engine.mock.respond
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AppTest {
    @Test
    fun copiesCodeAndOpensGitHub() =
        runComposeUiTest {
            val platform =
                FakePlatform { request ->
                    when (request.url.encodedPath) {
                        "/login/device/code" -> {
                            respond(
                                """{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","interval":5}""",
                            )
                        }

                        else -> {
                            respond("""{"error":"authorization_pending"}""")
                        }
                    }
                }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("ABCD-1234"))

            onNodeWithText("コピーして GitHub へ").performClick()

            assertEquals(listOf("ABCD-1234"), platform.copied)
            assertEquals(listOf("https://github.com/login/device"), platform.opened)
        }

    @Test
    fun signsOut() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("ログアウト"))

            onNodeWithText("ログアウト").performClick()

            waitUntilExactlyOneExists(hasText("Octavo"))
            assertNull(platform.tokenStore.token)
        }
}
