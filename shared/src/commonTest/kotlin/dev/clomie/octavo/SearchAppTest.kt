package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** GitHub の検索の、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class SearchAppTest {
    private val searches = Records<String>()
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            if ("(octavo)" in body || "USER" in body) searches += body
            val people =
                found(
                    """{"__typename": "User", "login": "hana-k", "name": "花", "avatarUrl": "https://example.com/a",
                        "viewerIsFollowing": true, "bio": "木の葉を集める"}""",
                    """{"__typename": "Organization", "login": "kinoha", "avatarUrl": "https://example.com/b",
                        "viewerIsFollowing": false, "bio": null}""",
                )
            when {
                "type: USER" in body -> respond("""{"data": {"search": $people}}""")
                "search(" in body -> respond("""{"data": {"search": ${found()}}}""")
                else -> respond("{}")
            }
        }

    /** 書いている間は探さず、検索のボタンを押すと、見ている種類だけを探す。戻ると、探した言葉が並ぶ */
    @Test
    fun searchesFromHome() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            openSearch()
            onNodeWithContentDescription("Search GitHub").performTextInput("octavo")
            waitForIdle()
            assertEquals(emptyList(), searches.all)

            onNodeWithContentDescription("Search GitHub").performImeAction()
            waitForOne(hasText("No matching pull requests"))
            assertContains(searches.all.single(), "is:pr (octavo)")

            onNodeWithText("People").performClick()
            waitForOne(hasText("木の葉を集める"))
            waitForOne(hasText("kinoha"))
            assertEquals(2, searches.all.size)

            // 消して書き直している間は、前の言葉で見つけたものを見せない
            onNodeWithContentDescription("Clear").performClick()
            onNodeWithContentDescription("Search GitHub").performTextInput("a")
            waitForNone(hasText("kinoha"))
            assertEquals(2, searches.all.size)

            onNodeWithContentDescription("Back").performClick()
            openSearch()
            waitForOne(hasText("octavo"))
            onNodeWithText("octavo").performClick()
            waitForOne(hasText("No matching pull requests"))
        }

    private fun ComposeUiTest.openSearch() {
        waitForOne(hasContentDescription("Search GitHub"))
        onNodeWithContentDescription("Search GitHub").performClick()
        waitForOne(hasContentDescription("Back"))
    }
}
