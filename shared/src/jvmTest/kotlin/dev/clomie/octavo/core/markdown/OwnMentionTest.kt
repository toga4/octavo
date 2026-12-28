package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.markdownActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OwnMentionTest {
    /** 名前を読み終えた後に背景が付いても、文字は動かない。ほかの人へのメンションには付かない */
    @Test
    fun marksOnlyOwnMention() {
        val unknown = pixelsFor(login = null)

        val first = assertNotNull(changedColumns(unknown, pixelsFor("nagi")))
        val second = assertNotNull(changedColumns(unknown, pixelsFor("Toga4")))

        assertTrue(first.last < second.first, "$first と $second が重なっている")
        assertNull(changedColumns(unknown, pixelsFor("hana-k")))
    }

    /** コードの行のように、名前を渡さずに組み立てた文では、だれへのメンションも強調しない */
    @Test
    fun marksNothingWithoutLogin() {
        val spans = readSpans(parseHtml(MENTIONS))

        for ((login, count) in listOf(null to 0, "toga4" to 1)) {
            val text = buildAnnotatedString { append(ShownSpans(spans, login = login), DarkOctavoColors, code = null) }
            assertEquals(count, text.getStringAnnotations(0, text.length).count { it.tag == OWN_MENTION }, "$login")
        }
    }

    /** 名前は、メンションのある本文を見せたときだけ読む */
    @Test
    fun loadsLoginOnlyForMentions() {
        for ((html, count) in listOf(MENTIONS to 1, "<p>メールは a@nagi.example へ</p>" to 0)) {
            val viewer = FakeViewer(null)
            runComposeUiTest {
                setContent { MarkdownView(readMarkdown(html), markdownActions(viewer = viewer)) }
                waitForIdle()
            }
            assertEquals(count, viewer.loadCount, html)
        }
    }

    private fun pixelsFor(login: String?): PixelMap {
        lateinit var pixels: PixelMap
        runComposeUiTest {
            val viewer = FakeViewer(null)
            setContent {
                OctavoTheme(darkTheme = false) {
                    Box(Modifier.testTag("text").background(Color.White).padding(4.dp)) {
                        MarkdownView(readMarkdown(MENTIONS), markdownActions(viewer = viewer))
                    }
                }
            }
            waitForIdle()
            viewer.login.value = login
            pixels = onNodeWithTag("text").captureToImage().toPixelMap()
        }
        return pixels
    }

    /** 色が変わった列の範囲。変わった所が無ければ null。文字の形が変わっていれば失敗する */
    private fun changedColumns(
        before: PixelMap,
        after: PixelMap,
    ): IntRange? {
        assertEquals(before.width to before.height, after.width to after.height)
        val changed =
            (0 until before.width).filter { x ->
                (0 until before.height).any { y ->
                    val isInk = before[x, y].red < INK
                    assertEquals(isInk, after[x, y].red < INK, "($x, $y) の文字が動いた")
                    before[x, y] != after[x, y]
                }
            }
        return if (changed.isEmpty()) null else changed.first()..changed.last()
    }

    private class FakeViewer(
        login: String?,
    ) : ViewerName {
        override val login = MutableStateFlow(login)
        var loadCount = 0

        override suspend fun load() {
            loadCount++
        }
    }

    private companion object {
        const val INK = 0.4f
        const val MENTIONS =
            "<p><a class=\"user-mention\" href=\"https://github.com/nagi\">@nagi</a> と " +
                "<a class=\"user-mention\" href=\"https://github.com/toga4\">@toga4</a> へ</p>"
    }
}
