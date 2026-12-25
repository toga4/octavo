package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImageServer
import dev.clomie.octavo.waitForOne
import kotlinx.coroutines.awaitCancellation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 項目の文を押したときに、チェックボックスとリンクのどちらが動くか */
@OptIn(ExperimentalTestApi::class)
class TaskTapTest {
    /** 切り替えたチェックボックスの番号と、開いたリンクを、起きた順に並べたもの */
    private val events = mutableListOf<Any>()

    @Test
    fun togglesByAnyLineOfText() =
        runComposeUiTest {
            show(task("$LONG_TEXT$LONG_TEXT"))
            val lines = lineCentersOf(LONG_TEXT)
            assertTrue(lines.size > 2)

            for (y in lines) for (x in listOf(MARK_X, TEXT_X, WIDTH - 1f)) tap(Offset(x, y))

            assertEquals(List<Any>(lines.size * 3) { 0 }, events)
        }

    /** リンクを押しても切り替わらず、指が少しずれてもリンクが開く */
    @Test
    fun opensLinkInText() =
        runComposeUiTest {
            show(task("$LONG_TEXT${link("リンク")}$LONG_TEXT"))
            val link = boundsOf("リンク")

            tap(link.center)
            tap(link.topCenter - Offset(0f, NEAR))
            tap(link.bottomCenter + Offset(0f, NEAR))

            assertEquals(List<Any>(3) { URL }, events)
        }

    /** 小さいリンクの上下の行の文を押しても、リンクが開かない */
    @Test
    fun togglesByLinesAroundLink() =
        runComposeUiTest {
            show(task("$LONG_TEXT${link("リンク")}$LONG_TEXT"))
            val link = boundsOf("リンク")

            tap(link.center - Offset(0f, link.height))
            tap(link.center + Offset(0f, link.height))

            assertEquals(listOf<Any>(0, 0), events)
        }

    @Test
    fun opensLinkOfInlineImage() =
        runComposeUiTest {
            installImageServer { awaitCancellation() }
            show(
                task(
                    """結果 <a href="$URL"><img alt="印" src="https://example.com/a.png" height="20" width="20"></a> を見る""",
                ),
            )
            waitForOne(hasContentDescription("印"))

            onNodeWithContentDescription("印", useUnmergedTree = true).performClick()

            assertEquals(listOf<Any>(URL), events)
        }

    /** 下に続くものは、その項目の文ではない */
    @Test
    fun keepsParentWhenChildIsTapped() =
        runComposeUiTest {
            show("${task("親<ul><li>点の項目</li></ul><ul>${item("子")}</ul><pre>コード</pre>")}<p>次の段落</p>")

            for (text in listOf("点の項目", "コード", "次の段落", "子", "親")) tap(boundsOf(text).center)

            assertEquals(listOf<Any>(1, 0), events)
        }

    @Test
    fun ignoresTapWhenBodyIsNotEditable() =
        runComposeUiTest {
            show(task("文${link("リンク")}"), canUpdate = false)

            tap(boundsOf("文").center)
            tap(boundsOf("リンク").center)

            assertEquals(listOf<Any>(URL), events)
        }

    private fun ComposeUiTest.show(
        html: String,
        canUpdate: Boolean = true,
    ) = setContent {
        val uriHandler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    events += uri
                }
            }
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            OctavoTheme {
                Box(Modifier.testTag(BODY).width(WIDTH.dp)) {
                    MarkdownView(
                        readMarkdown(html),
                        MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                        onToggleTask = if (canUpdate) ({ events += it }) else null,
                    )
                }
            }
        }
    }

    private fun ComposeUiTest.tap(position: Offset) {
        onNodeWithTag(BODY).performTouchInput { click(position) }
        waitForIdle()
    }

    /** 画面の中で、[text] の文字を描いた場所 */
    private fun ComposeUiTest.boundsOf(text: String): Rect {
        val (layout, origin) = layoutOf(text)
        val start = layout.layoutInput.text.indexOf(text)
        val first = layout.getBoundingBox(start)
        val last = layout.getBoundingBox(start + text.lastIndex)
        assertEquals(first.top, last.top, "$text が折り返している")
        return Rect(first.topLeft, last.bottomRight).translate(origin)
    }

    private fun ComposeUiTest.lineCentersOf(text: String): List<Float> {
        val (layout, origin) = layoutOf(text)
        return List(layout.lineCount) { origin.y + (layout.getLineTop(it) + layout.getLineBottom(it)) / 2 }
    }

    private fun ComposeUiTest.layoutOf(text: String): Pair<TextLayoutResult, Offset> {
        val node = onNode(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single() to node.positionInRoot
    }

    private fun task(content: String) = "<ul>${item(content)}</ul>"

    private fun item(content: String) = """<li class="task-list-item"><input type="checkbox"> $content</li>"""

    private fun link(text: String) = """<a href="$URL">$text</a>"""

    private companion object {
        const val BODY = "body"
        const val WIDTH = 240
        const val URL = "https://example.com"
        const val LONG_TEXT = "幅に収まらずに折り返す、長い項目の文を書く。"

        /** 印と、文の先頭の、左端からの距離 (dp) */
        const val MARK_X = 5f
        const val TEXT_X = 25f

        /** リンクを狙った指の、わずかなずれ (dp) */
        const val NEAR = 3f
    }
}
