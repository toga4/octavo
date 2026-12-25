package dev.clomie.octavo.core.markdown

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.clomie.octavo.core.design.OctavoTheme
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

    /** 本文の中の図が、画面に見える。大きさが返っただけでは、見えているとは限らない。見えた画面を `diagram.png` に残す */
    @Test
    fun showsDiagramInBody() =
        runComposeUiTest {
            val actions = MarkdownActions(onCopy = {}, onReload = {}, WebViewDiagramRenderer)
            val code = MarkdownBlock.Code(DIAGRAM.lines().map { MarkdownBlock.CodeLine(emptyList()) }, DIAGRAM)
            showOnBackground { MarkdownView(listOf(MarkdownBlock.Diagram(code)), actions) }

            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { actions.diagrams[DIAGRAM] != null }
            // 図を描けないと、元の文を見せる。その文を、図と取り違えない
            assertIs<DiagramResult.Drawn>(actions.diagrams[DIAGRAM])
            val _ = onNodeWithContentDescription("図").assertIsDisplayed()

            lateinit var screen: Bitmap
            try {
                waitUntil(timeoutMillis = DRAWING_MILLIS) {
                    screen = takeScreen()
                    screen.hasDrawing()
                }
            } finally {
                save(screen)
            }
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

    private fun takeScreen(): Bitmap =
        InstrumentationRegistry
            .getInstrumentation()
            .uiAutomation
            .takeScreenshot()
            .copy(Bitmap.Config.ARGB_8888, false)

    /** 時刻や操作の帯がある上下の端を除いて、背景と違う色が、図の箱や文字と言えるだけあるか */
    private fun Bitmap.hasDrawing(): Boolean {
        val edge = height / EDGE_PART
        val pixels = IntArray(width * (height - 2 * edge))
        getPixels(pixels, 0, width, 0, edge, width, height - 2 * edge)
        // 図は画面の上に寄せて置き、下の端までは届かない
        val background = pixels.last()
        return pixels.count { it != background } > pixels.size / DRAWN_PART
    }

    private fun save(screen: Bitmap) {
        val file =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext.filesDir
                .resolve("diagram.png")
        assertTrue(file.outputStream().use { screen.compress(Bitmap.CompressFormat.PNG, 100, it) })
    }

    private companion object {
        const val DIAGRAM = "graph TD\n  A[差分を開く] --> B{行の見せ方}\n  B --> C[折り返し]"
        const val TIMEOUT_MILLIS = 30_000L
        const val DRAWING_MILLIS = 15_000L
        const val EDGE_PART = 10

        /** 図の枠の線だけでは、この割合に届かない */
        const val DRAWN_PART = 100
    }
}
