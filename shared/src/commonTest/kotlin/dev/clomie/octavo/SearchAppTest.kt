package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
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
    protected val codeSearches = Records<String>()
    protected val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            if ("search(" in body) searches += body
            val people =
                found(
                    """{"__typename": "User", "login": "hana-k", "name": "花", "avatarUrl": "https://example.com/a",
                        "viewerIsFollowing": true, "bio": "木の葉を集める"}""",
                    """{"__typename": "Organization", "login": "kinoha", "avatarUrl": "https://example.com/b",
                        "viewerIsFollowing": false, "bio": null}""",
                )
            when {
                request.url.encodedPath == "/search/code" -> {
                    codeSearches += request.url.parameters["q"].orEmpty()
                    respond(CODE)
                }

                "content0" in body -> {
                    respond(FILE)
                }

                "type: USER" in body -> {
                    respond("""{"data": {"search": $people}}""")
                }

                "search(" in body -> {
                    respond("""{"data": {"search": ${found()}}}""")
                }

                else -> {
                    respond("{}")
                }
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

            onNodeWithText("People").performScrollTo().performClick()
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

    /** 見つけたコードを押すと、そのファイルを開く。戻ると、もう一度探さずに、見つけたものを見せる */
    @Test
    fun opensFoundCode() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            openFoundCode()

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("Commits"))
            waitForOne(hasText("val width = 1"))
            assertEquals(listOf("width"), codeSearches.all)
        }

    /** 書いている言葉に合う条件と値を、順に選んで書ける。種類を替えると、使えない条件を伝える */
    @Test
    fun writesConditionBySuggestions() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            openSearch()
            onNodeWithContentDescription("Search GitHub").performTextInput("lab")
            onNodeWithText("label:").performClick()
            onNodeWithText("good first issue").performClick()
            onNodeWithContentDescription("Search GitHub").performImeAction()
            waitForOne(hasText("No matching pull requests"))
            assertContains(searches.all.single(), """is:pr (label:\"good first issue\")""")

            onNodeWithText("People").performScrollTo().performClick()

            waitForOne(hasText("Not supported for people: label:"))
        }

    protected fun ComposeUiTest.openFoundCode() {
        openSearch()
        onNodeWithContentDescription("Search GitHub").performTextInput("width")
        onNodeWithContentDescription("Search GitHub").performImeAction()
        waitForOne(hasText("No matching pull requests"))

        onNodeWithText("Code").performScrollTo().performClick()
        waitForOne(hasText("Row.kt"))
        onNodeWithText("val width = 1").performClick()
        waitForOne(hasText("fun height() = 2", substring = true))
    }

    private fun ComposeUiTest.openSearch() {
        waitForOne(hasContentDescription("Search GitHub"))
        onNodeWithContentDescription("Search GitHub").performClick()
        waitForOne(hasContentDescription("Back"))
    }

    private companion object {
        const val CODE =
            """{"total_count": 1, "items": [{"path": "src/Row.kt", "url": "https://api.github.com/a?ref=c0ffee",
              "repository": {"name": "octavo", "owner": {"login": "toga4"}}, "text_matches": [{"property": "content",
              "fragment": "val width = 1", "matches": [{"text": "width", "indices": [4, 9]}]}]}]}"""
        const val FILE =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "commit0": {"oid": "c0ffee"},
              "content0": {"byteSize": 32, "isTruncated": false, "text": "val width = 1\nfun height() = 2\n"}}}}"""
    }
}
