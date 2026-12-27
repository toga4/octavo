package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ItemsBlockTest {
    /** 端末の設定で文字を大きくしても、チェックボックスは文字と中心がそろい、同じくらいの大きさになる */
    @Test
    fun alignsCheckboxWithText() {
        for (fontScale in listOf(1f, 1.5f)) {
            val (box, text) = inkOf("""<ul><li class="task-list-item"><input type="checkbox"> 国</li></ul>""", fontScale)

            val shift = abs(box.center - text.center) / DENSITY
            assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
            val ratio = box.length.toFloat() / text.length
            assertTrue(ratio in 0.9f..1.25f, "文字の倍率が $fontScale のとき、文字の $ratio 倍の大きさになっている")
        }
    }

    /** 項目の頭の点も、文字と中心がそろい、見落とさない大きさになる */
    @Test
    fun alignsBulletWithText() {
        for (fontScale in listOf(1f, 1.5f)) {
            val (bullet, text) = inkOf("<ul><li>国</li></ul>", fontScale)

            val shift = abs(bullet.center - text.center) / DENSITY
            assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
            val ratio = bullet.length.toFloat() / text.length
            assertTrue(ratio in 0.35f..0.5f, "文字の倍率が $fontScale のとき、文字の $ratio 倍の大きさになっている")
        }
    }

    /** 点・チェックボックス・1 桁の番号では、文の始まりがそろう。点とチェックボックスは、中心もそろう */
    @Test
    fun alignsTextsAcrossLists() {
        val task = """<li class="task-list-item"><input type="checkbox"> 国</li>"""
        for (fontScale in listOf(1f, 1.5f)) {
            val lists = listOf("<ul><li>国</li></ul>", "<ul>$task</ul>", "<ol><li>国</li><li>国</li></ol>")
            assertEquals(1, lists.flatMap { textStarts(it, fontScale) }.distinct().size, "文字の倍率が $fontScale")

            val (bullet, box) = lists.take(2).map { pixelsOf(it, fontScale).columnsOfMark() }
            val shift = abs(bullet.center - box.center) / DENSITY
            assertTrue(shift <= 0.5f, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
        }
    }

    /** 桁の多い番号があれば、同じ一覧のすべての項目を、その番号に合わせる */
    @Test
    fun alignsTextsInLongList() {
        for (start in listOf(8, 98)) {
            val list = "<ol start=\"$start\">" + "<li>国</li>".repeat(4) + "</ol>"
            for (fontScale in listOf(1f, 1.5f)) {
                assertEquals(1, textStarts(list, fontScale).distinct().size, "$start から")
                val (number, text) = columnsOfLastItem(list, fontScale)
                val gap = (text.first - number.last) / DENSITY
                assertTrue(gap in 3f..8f * fontScale, "$start からの番号と文の間が $gap dp ある")
            }
        }
    }

    /** 参照の状態のアイコンも、文字と中心がそろう。文字には下線があるため、項目の頭の点と比べる */
    @Test
    fun alignsReferenceIconWithText() {
        val url = "https://github.com/toga4/octavo/issues/1"
        val html = """<ul><li><a class="issue-link" data-url="$url" href="$url">#1</a></li></ul>"""
        val item = ReferencedItem("国") { StateLook("Open", Glyph.Issue, Color.Black) }
        val store = ReferenceStore { references -> references.associateWith { item } }
        runBlocking { store.load(readMarkdown(html).references()) }

        for (fontScale in listOf(1f, 1.5f)) {
            val pixels = pixelsOf(html, fontScale, MarkdownRenderers(references = store))
            val bulletEnd = pixels.endOfInk(from = 0)
            val iconStart = (bulletEnd + 1 until pixels.width).first { x -> pixels.rowsIn(x..x).any() }
            val bullet = pixels.inkIn(0..bulletEnd)
            val icon = pixels.inkIn(iconStart..pixels.endOfInk(from = iconStart))

            val shift = abs(bullet.center - icon.center) / DENSITY
            assertTrue(shift <= 0.5f * fontScale, "文字の倍率が $fontScale のとき、中心が $shift dp ずれている")
        }
    }

    /** 項目の頭の印と、四角い字の「国」の、上の端から下の端まで (px) */
    private fun inkOf(
        html: String,
        fontScale: Float,
    ): Pair<IntRange, IntRange> {
        val pixels = pixelsOf(html, fontScale)
        val markEnd = pixels.endOfInk(from = 0)
        return pixels.inkIn(0..markEnd) to pixels.inkIn(markEnd + 1 until pixels.width)
    }

    /** 「国」と書いた文の、左の端 */
    private fun textStarts(
        html: String,
        fontScale: Float,
    ): List<Float> {
        val starts = mutableListOf<Float>()
        render(html, fontScale) {
            onAllNodesWithText("国", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .mapTo(starts) { it.positionInRoot.x }
        }
        return starts
    }

    /** 最後の項目の、番号と文の左右の端 */
    private fun columnsOfLastItem(
        html: String,
        fontScale: Float,
    ): Pair<IntRange, IntRange> {
        lateinit var columns: List<IntRange>
        render(html, fontScale) {
            val pixels = onNodeWithTag("item").captureToImage().toPixelMap()
            val bounds = onAllNodesWithText("国", useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot
            val rows = bounds.top.toInt()..<minOf(bounds.bottom.toInt(), pixels.height)
            val start = bounds.left.toInt()
            columns =
                listOf(0..<start, start..<pixels.width).map { range ->
                    val inked = range.filter { x -> rows.any { y -> pixels[x, y].red < INK } }
                    inked.first()..inked.last()
                }
        }
        return columns.first() to columns.last()
    }

    /** 行頭の印の、左右の端 */
    private fun PixelMap.columnsOfMark(): IntRange =
        (0 until width).first { x -> rowsIn(x..x).any() }..endOfInk(from = 0)

    private fun pixelsOf(
        html: String,
        fontScale: Float,
        renderers: MarkdownRenderers = MarkdownRenderers(),
    ): PixelMap {
        lateinit var pixels: PixelMap
        render(html, fontScale, renderers) { pixels = onNodeWithTag("item").captureToImage().toPixelMap() }
        return pixels
    }

    private fun render(
        html: String,
        fontScale: Float,
        renderers: MarkdownRenderers = MarkdownRenderers(),
        block: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale)) {
                OctavoTheme(darkTheme = false) {
                    Box(Modifier.testTag("item").background(Color.White)) {
                        MarkdownView(
                            readMarkdown(html),
                            MarkdownActions(onCopy = {}, onReload = {}, renderers),
                        )
                    }
                }
            }
        }
        block()
    }

    /** [from] から右で、最初に描いてあるものの、右の端 */
    private fun PixelMap.endOfInk(from: Int): Int =
        (from until width)
            .filter { x -> rowsIn(x..x).any() }
            .zipWithNext()
            .first { (left, right) -> right - left > 1 }
            .first

    private fun PixelMap.inkIn(columns: IntRange): IntRange = rowsIn(columns).toList().let { it.first()..it.last() }

    private fun PixelMap.rowsIn(columns: IntRange): Sequence<Int> =
        (0 until height).asSequence().filter { y -> columns.any { x -> this[x, y].red < INK } }

    private val IntRange.center: Float get() = (first + last) / 2f
    private val IntRange.length: Int get() = last - first + 1

    private companion object {
        const val DENSITY = 3f
        const val INK = 0.7f
    }
}
