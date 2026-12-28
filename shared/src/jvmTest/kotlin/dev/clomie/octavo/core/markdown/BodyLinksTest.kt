package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.test.assertEquals

/** 本文の中のリンクを押す */
@OptIn(ExperimentalTestApi::class)
class BodyLinksTest {
    private val opened = mutableListOf<String>()

    /** 番号を押すと、その番号の脚注を、本文の終わりにあるものとは別に見せる。脚注の中のリンクは、いつもどおりに開く */
    @Test
    fun showsFootnote() =
        runComposeUiTest {
            show(NOTES)
            onAllNodesWithText("2 つ目の脚注").assertCountEquals(1)

            onNodeWithText("後の文2").performFirstLinkClick()
            waitForIdle()

            onAllNodesWithText("2 つ目の脚注").assertCountEquals(2)
            onAllNodesWithText("1 つ目の脚注").assertCountEquals(1)
            onAllNodesWithText("2 つ目の脚注")[1].performFirstLinkClick()
            assertEquals(listOf("https://example.com/2"), opened)
        }

    /** 重ねて見せた脚注の中の番号を押すと、その番号の脚注に替わる */
    @Test
    fun followsNumberInFootnote() =
        runComposeUiTest {
            show("<p>文${number(1)}</p>${section(note(1, "詳しくは${number(2)}"), note(2, "別の脚注"))}")
            onNodeWithText("文1").performFirstLinkClick()
            waitForIdle()

            onAllNodesWithText("詳しくは2")[1].performFirstLinkClick()
            waitForIdle()

            onAllNodesWithText("詳しくは2").assertCountEquals(1)
            onAllNodesWithText("別の脚注").assertCountEquals(2)
            assertEquals(emptyList(), opened)
        }

    /** 指す脚注が本文に無い番号を押しても、ブラウザで開かない */
    @Test
    fun ignoresMissingFootnote() =
        runComposeUiTest {
            show("<p>文${number(3)}</p>")

            onNodeWithText("文3").performFirstLinkClick()

            assertEquals(emptyList(), opened)
        }

    @Test
    fun screen() =
        renderScreen(
            "markdown-footnote",
            interact = { press(x = 59f, y = 21f) },
        ) { MarkdownView(readMarkdown(NOTES), markdownActions(), Modifier.padding(ScreenEdge)) }

    private fun ComposeUiTest.show(html: String) =
        setContent {
            val handler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        opened += uri
                    }
                }
            CompositionLocalProvider(LocalUriHandler provides handler) {
                OctavoTheme { MarkdownView(readMarkdown(html), markdownActions()) }
            }
        }

    private companion object {
        fun number(value: Int) =
            """<sup><a href="#user-content-fn-$value-0a" id="user-content-fnref-$value-0a" data-footnote-ref="">$value</a></sup>"""

        fun note(
            value: Int,
            text: String,
        ) = """<li id="user-content-fn-$value-0a"><p>$text """ +
            """<a href="#user-content-fnref-$value-0a" data-footnote-backref="">↩</a></p></li>"""

        fun section(vararg notes: String) =
            """<section data-footnotes="" class="footnotes"><h2 class="sr-only">Footnotes</h2><ol>""" +
                notes.joinToString("") + "</ol></section>"

        val NOTES =
            "<p>前の文${number(1)}</p><p>後の文${number(2)}</p>" +
                section(note(1, "1 つ目の脚注"), note(2, """<a href="https://example.com/2">2 つ目の脚注</a>"""))
    }
}
