package dev.clomie.octavo.core.code

import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.NewContextMenu
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownSpan
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.searchWordAt
import dev.clomie.octavo.waitForCondition
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class JvmCodeSearchMenuTest : CodeSearchMenuTest() {
    private val searched = mutableListOf<String>()

    @get:Rule
    val contextMenu = NewContextMenu()

    /** 差分に付いたコメントの中のコードのように、選べる範囲が入れ子になっていても、選んだ範囲の項目だけを並べる */
    @Test
    fun hidesItemsOfOuterArea() =
        runComposeUiTest {
            setMenuContent(onSearch = {}) {
                CodeSelectionArea(remember { SelectionState() }, onCopy = {}) {
                    DisableSelection { CodeSelectionArea(remember { SelectionState() }, onCopy = {}) { Text("main") } }
                }
            }

            // マウスでは、外側の範囲が先に受け取り、内側の文字を選べない
            onNodeWithText("main").performTouchInput { longClick() }

            waitForCondition { SearchInRepository in menu.keys }
            assertEquals(menu.keys.distinct(), menu.keys)
        }

    /** 本文の Markdown のコードも選べる。項目を押すと、選んだ文字を探す */
    @Test
    fun searchesCodeInMarkdown() =
        runComposeUiTest {
            showMarkdown("val width = 1")

            searchWordAt(onNodeWithText("val width = 1"), ON_FIRST_WORD)

            assertEquals(listOf("val"), searched)
        }

    private fun ComposeUiTest.showMarkdown(code: String) =
        setContent {
            CompositionLocalProvider(LocalCodeSearch provides { searched += it }) {
                val line = MarkdownBlock.CodeLine(listOf(MarkdownSpan(code)))
                OctavoTheme { MarkdownView(listOf(MarkdownBlock.Code(listOf(line), code)), markdownActions()) }
            }
        }

    private companion object {
        /** コードの左の余白を過ぎた、1 つ目の名前の上 */
        const val ON_FIRST_WORD = 16f
    }
}
