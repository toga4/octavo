package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class JvmSearchAppTest : SearchAppTest() {
    @get:Rule
    val contextMenu = NewContextMenu()

    /** ファイルで選んだ名前を、そのリポジトリの中からすぐに探す。戻ると、選んでいたファイルに戻る */
    @Test
    fun searchesSelectedCode() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            openFoundCode()

            searchWordAt(onNodeWithText("val width = 1", substring = true), ON_WIDTH)
            waitForOne(hasText("All of GitHub"))
            waitForOne(hasText("Row.kt"))
            // マウスで名前を選ぶと、1 回目のクリックで、使われている所も探す
            assertEquals("repo:toga4/octavo width", codeSearches.all.last())

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("fun height() = 2", substring = true))
        }

    /** ファイルで選んだ文字を、ほかのアプリに送る */
    @Test
    fun sharesSelectedText() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            openFoundCode()

            openMenuAt(onNodeWithText("val width = 1", substring = true), ON_WIDTH)
            waitForOne(hasText("Share"))
            onNodeWithText("Share").performClick()

            assertEquals(listOf("width"), platform.sharedTexts)
        }

    private companion object {
        const val ON_WIDTH = 90f
    }
}
