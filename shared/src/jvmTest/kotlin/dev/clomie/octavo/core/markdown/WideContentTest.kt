package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.clomie.octavo.core.design.OctavoTheme
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WideContentTest {
    @Test
    fun foldsWideTable() =
        runComposeUiTest {
            show("<table><tr><td>$LONG</td><td>$LONG</td><td>最後の列</td></tr></table>")
            onNodeWithText("最後の列").assertIsNotDisplayed()

            onNodeWithContentDescription("Wrap long lines").performClick()

            onNodeWithText("最後の列").assertIsDisplayed()
            val _ = onNodeWithContentDescription("Scroll long lines").assertIsDisplayed()
        }

    /** 横に送る表でも、文章は画面より長い 1 行にしない */
    @Test
    fun wrapsLongTextInScrolledTable() =
        runComposeUiTest {
            show("<table><tr><td>${LONG.repeat(5)}</td><td>${"別の文".repeat(50)}</td></tr></table>")

            assertTrue(onNodeWithText(LONG, substring = true).getUnclippedBoundsInRoot().width <= 240.dp)
        }

    @Test
    fun foldsWideCode() =
        runComposeUiTest {
            show("<pre>${"name ".repeat(40)}</pre>")
            val _ = onNodeWithContentDescription("Copy code").assertIsDisplayed()

            onNodeWithContentDescription("Wrap long lines").performClick()

            assertTrue(onNodeWithText("name", substring = true).getUnclippedBoundsInRoot().width <= WIDTH)
        }

    @Test
    fun hidesToggleWhenContentFits() {
        for (html in listOf("<table><tr><td>短い</td><td>表</td></tr></table>", "<pre>val a = 1</pre>")) {
            runComposeUiTest {
                show(html)
                onNodeWithContentDescription("Wrap long lines").assertIsNotDisplayed()
            }
        }
    }

    private fun ComposeUiTest.show(html: String) =
        setContent {
            OctavoTheme {
                Box(Modifier.width(WIDTH)) {
                    MarkdownView(
                        readMarkdown(html),
                        MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                    )
                }
            }
        }

    private companion object {
        val WIDTH = 360.dp
        const val LONG = "すべてのリポジトリの PR を、更新の新しい順に並べる"
    }
}
