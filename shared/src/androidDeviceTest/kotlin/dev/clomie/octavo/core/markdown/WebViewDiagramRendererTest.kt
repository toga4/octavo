package dev.clomie.octavo.core.markdown

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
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
    fun drawsDiagram() {
        val drawn = assertIs<DiagramResult.Drawn>(draw("graph TD\n  A[差分を開く] --> B{行の見せ方}\n  B --> C[折り返し]"))

        assertTrue(drawn.height > drawn.width, "$drawn")
    }

    @Test
    fun reportsBrokenDiagram() {
        assertEquals(DiagramResult.Failed, draw("graph TD\n  A -->"))
    }

    /** 図を描き、結果を返す。描いた画面を `diagram.png` に残す */
    private fun draw(source: String): DiagramResult? {
        var result: DiagramResult? = null
        runComposeUiTest {
            setContent {
                OctavoTheme {
                    Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) {
                        WebViewDiagramRenderer.Diagram(
                            DiagramRequest(source, OctavoTheme.colors.toDiagramTheme()),
                            isZoomable = true,
                            onResult = { result = it },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 60_000) { result != null }
            waitForIdle()
            if (result is DiagramResult.Drawn) saveScreen()
        }
        return result
    }

    private fun saveScreen() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = instrumentation.targetContext.filesDir.resolve("diagram.png")
        val isSaved =
            file.outputStream().use {
                instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        assertTrue(isSaved)
    }
}
