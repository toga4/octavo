package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImages
import dev.clomie.octavo.markdownActions
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InlineCodeTest {
    /** 1 行に 1 つずつ入る幅にして、背景を上から順に調べる */
    @Test
    fun separatesBoxesOfFollowingLines() {
        for (fontScale in listOf(1f, 1.5f)) {
            val boxes = boxesOf("<code>Hjg</code> <code>Hjg</code> <code>Hjg</code>", 40.dp * fontScale, fontScale)

            assertEquals(3, boxes.size)
            for ((upper, lower) in boxes.zipWithNext()) {
                val gap = (lower.rows.first - upper.rows.last) / DENSITY
                assertTrue(gap >= 2f * fontScale, "文字の倍率が $fontScale のとき、背景の間が $gap dp しかない")
            }
        }
    }

    /** 折り返したコードも、背景の端に文字が付かない */
    @Test
    fun keepsTextAwayFromEdges() {
        val texts = listOf("<code>HHHH</code>", "続く<code>HHHH</code>を", "<code>HHHHHHHHHHHHHHHH</code>")
        for (text in texts) {
            for (box in boxesOf(text, 80.dp)) {
                val left = (box.ink.first - box.columns.first) / DENSITY
                val right = (box.columns.last - box.ink.last) / DENSITY
                assertTrue(left in 4f..7f && right in 4f..7f, "$text の余白が、左は $left dp、右は $right dp ある")
            }
        }
    }

    /** 文中の画像の後ろでも、折り返した後の行でも、背景は文字の位置に付く */
    @Test
    fun followsInlineImages() {
        installImages(width = 20, height = 20) { true }
        val image = """<img class="emoji" alt=":octocat:" src="https://example.com/a.png" height="20" width="20">"""
        val texts =
            listOf("$image<code>HHHH</code>", "$image と $image<code>HHHH</code>", image.repeat(5) + "<code>HHHH</code>")
        for (text in texts) {
            val box = boxesOf(text, 100.dp).single()
            val left = (box.ink.first - box.columns.first) / DENSITY
            val right = (box.columns.last - box.ink.last) / DENSITY
            assertTrue(left in 4f..7f && right in 4f..7f, "$text の余白が、左は $left dp、右は $right dp ある")
        }
    }

    /** 余白の空白を足しても、折り返せる所は変わらない */
    @Test
    fun breaksLinesAroundCode() {
        val list = "「<code>Wrap</code>」、<code>Fold</code>、<code>Open</code>"
        assertEquals(listOf("「Wrap」、", "Fold、", "Open"), linesOf(list, 80.dp))
        assertEquals(listOf("続く", "Expand", "と書く"), linesOf("続く<code>Expand</code>と書く", 60.dp))
    }

    private fun linesOf(
        html: String,
        width: Dp,
    ): List<String> {
        lateinit var layout: TextLayoutResult
        runComposeUiTest {
            show(html, width, fontScale = 1f)
            val results = mutableListOf<TextLayoutResult>()
            val node = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNode()
            val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            layout = results.single()
        }
        val text = layout.layoutInput.text
        return (0 until layout.lineCount).map { line ->
            text.substring(layout.getLineStart(line), layout.getLineEnd(line)).filterNot { it.isWhitespace() }
        }
    }

    /** 背景 1 つの範囲と、その中の文字がある列 (px) */
    private class CodeBox(
        val rows: IntRange,
        val columns: IntRange,
        val ink: IntRange,
    )

    private fun boxesOf(
        html: String,
        width: Dp,
        fontScale: Float = 1f,
    ): List<CodeBox> {
        lateinit var pixels: PixelMap
        runComposeUiTest {
            show(html, width, fontScale)
            pixels = onNodeWithTag("text").captureToImage().toPixelMap()
        }
        return pixels.boxes()
    }

    private fun ComposeUiTest.show(
        html: String,
        width: Dp,
        fontScale: Float,
    ) = setContent {
        CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale)) {
            OctavoTheme(darkTheme = false) {
                // 折り返した所の背景は、文の端からはみ出す
                Box(
                    Modifier
                        .testTag("text")
                        .background(Color.White)
                        .padding(horizontal = 12.dp)
                        .width(width),
                ) {
                    MarkdownView(readMarkdown("<p>$html</p>"), markdownActions())
                }
            }
        }
    }

    /** 上から順に見つけた背景。角は丸いため、行の範囲は、背景の色が最も多い列で調べる */
    private fun PixelMap.boxes(): List<CodeBox> {
        val column = (0 until width).maxBy { x -> (0 until height).count { y -> this[x, y].isBox() } }
        val rows = (0 until height).filter { y -> this[column, y].isBox() }
        val starts = rows.filter { it - 1 !in rows }
        val ends = rows.filter { it + 1 !in rows }
        return starts.zip(ends) { start, end ->
            val middle = (start + end) / 2
            val columns = (0 until width).filter { x -> this[x, middle].isBox() }.let { it.first()..it.last() }
            val ink = columns.filter { x -> (start..end).any { y -> this[x, y].red < INK } }
            assertTrue(ink.isNotEmpty(), "背景の中に文字が無い")
            CodeBox(start..end, columns, ink.first()..ink.last())
        }
    }

    /** 背景は半透明で、重ねた色は描くときに丸まるため、わずかな違いを許す */
    private fun Color.isBox(): Boolean =
        listOf(red - LightBox.red, green - LightBox.green, blue - LightBox.blue).all { abs(it) < TOLERANCE }

    private companion object {
        const val DENSITY = 3f
        const val INK = 0.5f
        const val TOLERANCE = 0.01f
        val LightBox = Color(0xFF4F5E6C).copy(alpha = 0.15f).compositeOver(Color.White)
    }
}
