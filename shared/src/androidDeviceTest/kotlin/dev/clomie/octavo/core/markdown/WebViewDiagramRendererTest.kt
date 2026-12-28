package dev.clomie.octavo.core.markdown

import android.graphics.Bitmap
import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.clomie.octavo.awaitDrawing
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.findWebView
import dev.clomie.octavo.saveAs
import dev.clomie.octavo.takeScreen
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Robolectric の WebView は JavaScript を動かさないため、エミュレータで確かめる */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class WebViewDiagramRendererTest {
    @Test
    fun measuresDiagram() {
        val drawn = assertIs<DiagramResult.Drawn>(resultOf(DIAGRAM))

        assertTrue(drawn.height > drawn.width, "$drawn")
    }

    @Test
    fun reportsBrokenDiagram() {
        assertEquals(DiagramResult.Failed, resultOf("graph TD\n  A -->"))
    }

    /**
     * 本文の中の図が、画面に見える。大きさが返っただけでは、見えているとは限らない。見えた画面を `diagram.png` に残す。
     *
     * 大きさが分かるまでの仮の枠に縮んだ図を見せると、枠を直したときに動く。初めに見えた所が、その後も変わらないことを確かめる。
     * WebView は図を上から順に塗るため、初めに見えた図は、下の方が欠けていてよい。
     */
    @Test
    fun showsDiagramInBody() =
        runComposeUiTest {
            val actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers(WebViewDiagramRenderer))
            val code = MarkdownBlock.Code(DIAGRAM.lines().map { MarkdownBlock.CodeLine(emptyList()) }, DIAGRAM)
            lateinit var root: View
            showOnBackground {
                root = LocalView.current
                MarkdownView(listOf(MarkdownBlock.Diagram(code)), actions)
            }

            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { actions.diagrams[DIAGRAM] != null }
            // 図を描けないと、元の文を見せる。その文を、図と取り違えない
            val drawn = assertIs<DiagramResult.Drawn>(actions.diagrams[DIAGRAM])
            val _ = onNodeWithContentDescription("Diagram").assertIsDisplayed()

            var screen = takeScreen()
            try {
                waitUntil(timeoutMillis = DRAWING_MILLIS) {
                    screen = takeScreen()
                    screen.hasDrawing()
                }
                val first = screen.body()
                assertFrameFits(runOnIdle { checkNotNull(root.rootView.findWebView()) }, drawn)
                awaitDrawing()
                screen = takeScreen()
                assertUnmoved(first, screen.body())
            } finally {
                screen.saveAs("diagram.png")
            }
        }

    /** ページの枠が、図と同じ縦横の比になっている。違うなら、ページは、枠が合うのを待つのをやめて図を見せている */
    private fun ComposeUiTest.assertFrameFits(
        web: WebView,
        drawn: DiagramResult.Drawn,
    ) {
        var frame: String? = null
        runOnUiThread { web.evaluateJavascript("[innerWidth, innerHeight].join()") { frame = it } }
        waitUntil(timeoutMillis = DRAWING_MILLIS) { frame != null }
        val (width, height) = checkNotNull(frame).trim('"').split(',').map(String::toFloat)
        assertEquals(drawn.width.toFloat() / drawn.height, width / height, 0.02f, "$frame $drawn")
    }

    /** [first] に見えた所が、[last] でも変わらない */
    private fun assertUnmoved(
        first: IntArray,
        last: IntArray,
    ) {
        val seen = first.indices.filter { first[it] != first.last() }
        val changed = seen.count { first[it] != last[it] }
        assertTrue(changed < seen.size / DRAWN_PART, "$changed / ${seen.size}")
    }

    /** 2 回目の指を離さずに下へ動かすと、押した所を中心に拡大する。上へ動かすと、全体が収まる大きさに戻る */
    @Test
    fun zoomsWithOneFinger() =
        runComposeUiTest {
            var result: DiagramResult? = null
            lateinit var root: View
            showOnBackground {
                root = LocalView.current
                WebViewDiagramRenderer.Diagram(
                    DiagramRequest(DIAGRAM, OctavoTheme.colors.toDiagramTheme()),
                    isZoomable = true,
                    onResult = { result = it },
                    modifier = Modifier.fillMaxSize().testTag("Diagram"),
                )
            }
            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { result != null }
            val web = runOnIdle { checkNotNull(root.rootView.findWebView()) }

            fun drag(distance: Float) {
                val _ =
                    onNodeWithTag("Diagram").performTouchInput {
                        val spot = Offset(width * SPOT_X, height * SPOT_Y)
                        down(spot)
                        up()
                        advanceEventTime(TAP_INTERVAL_MILLIS)
                        down(spot)
                        repeat(DRAG_STEPS) { moveBy(Offset(0f, distance / DRAG_STEPS)) }
                        up()
                    }
            }
            drag(distance = web.height / 3f)
            val zoomed = readViewport(web)
            assertTrue(zoomed.scale > 2f, "$zoomed")
            // 押した所にあった点が、そのまま指の下にある
            val x = web.width * SPOT_X / zoomed.density
            val y = web.height * SPOT_Y / zoomed.density
            assertEquals(x, zoomed.left + x / zoomed.scale, 2f, "$zoomed")
            assertEquals(y, zoomed.top + y / zoomed.scale, 2f, "$zoomed")

            drag(distance = -web.height / 2f)

            assertEquals(1f, readViewport(web).scale, 0.01f)
        }

    /** ページのうち、見えている部分 */
    private data class Viewport(
        val scale: Float,
        val left: Float,
        val top: Float,
        val density: Float,
    )

    /** WebView は、倍率と位置を、次に描くときにページへ伝える。変わり終えるまで待って読む */
    private fun ComposeUiTest.readViewport(web: WebView): Viewport {
        var last: String? = null
        waitUntil(timeoutMillis = DRAWING_MILLIS) {
            var next: String? = null
            runOnUiThread {
                web.evaluateJavascript(
                    "[visualViewport.scale, visualViewport.pageLeft, visualViewport.pageTop, devicePixelRatio].join()",
                ) { next = it }
            }
            Thread.sleep(SETTLE_MILLIS)
            (next != null && next == last).also { last = next }
        }
        val (scale, left, top, density) = checkNotNull(last).trim('"').split(',').map(String::toFloat)
        return Viewport(scale, left, top, density)
    }

    private fun resultOf(source: String): DiagramResult? {
        var result: DiagramResult? = null
        runComposeUiTest {
            showOnBackground {
                WebViewDiagramRenderer.Diagram(
                    DiagramRequest(source, OctavoTheme.colors.toDiagramTheme()),
                    isZoomable = true,
                    onResult = { result = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { result != null }
        }
        return result
    }

    private fun ComposeUiTest.showOnBackground(content: @Composable () -> Unit) =
        setContent {
            OctavoTheme {
                Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { content() }
            }
        }

    /** 時刻や操作の帯がある上下の端を除いた画素 */
    private fun Bitmap.body(): IntArray {
        val edge = height / EDGE_PART
        val pixels = IntArray(width * (height - 2 * edge))
        getPixels(pixels, 0, width, 0, edge, width, height - 2 * edge)
        return pixels
    }

    /** 背景と違う色が、図の箱や文字と言えるだけあるか */
    private fun Bitmap.hasDrawing(): Boolean {
        val pixels = body()
        // 図は画面の上に寄せて置き、下の端までは届かない
        val background = pixels.last()
        return pixels.count { it != background } > pixels.size / DRAWN_PART
    }

    private companion object {
        const val DIAGRAM = "graph TD\n  A[差分を開く] --> B{行の見せ方}\n  B --> C[折り返し]"
        const val TIMEOUT_MILLIS = 30_000L
        const val DRAWING_MILLIS = 15_000L
        const val EDGE_PART = 10

        /** 押す所。中央では、押した所を中心に拡大したかを確かめられない */
        const val SPOT_X = 0.3f
        const val SPOT_Y = 0.4f
        const val TAP_INTERVAL_MILLIS = 80L
        const val DRAG_STEPS = 12
        const val SETTLE_MILLIS = 300L

        /** 100 分の 1。図の枠の線だけでは、画面のこの割合に届かない */
        const val DRAWN_PART = 100
    }
}
