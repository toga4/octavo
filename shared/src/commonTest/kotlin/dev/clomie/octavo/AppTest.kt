package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import io.ktor.client.engine.mock.respond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class AppTest {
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
    fun requestsNewCodeAfterSigningOut() =
        runComposeUiTest {
            var codes = 0
            val platform =
                FakePlatform { request ->
                    when (request.url.encodedPath) {
                        "/login/device/code" -> {
                            codes++
                            respond(
                                """{"device_code":"d","user_code":"CODE-$codes","verification_uri":"https://github.com/login/device","interval":0}""",
                            )
                        }

                        // 1 つ目のコードだけを承認する
                        "/login/oauth/access_token" -> {
                            val answer =
                                if (codes ==
                                    1
                                ) {
                                    """"access_token":"token-1""""
                                } else {
                                    """"error":"slow_down","interval":60"""
                                }
                            respond("{$answer}")
                        }

                        else -> {
                            respond("{}")
                        }
                    }
                }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("ログアウト"))

            onNodeWithText("ログアウト").performClick()

            waitUntilExactlyOneExists(hasText("CODE-2"))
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
