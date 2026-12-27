package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.resources.Res
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiagramBlockTest {
    @Test
    fun fitsDiagram() =
        runComposeUiTest {
            val _ = show(FakeRenderer(DiagramResult.Drawn(200, 960)))

            onNodeWithTag("図 false").assertWidthIsEqualTo(100.dp).assertHeightIsEqualTo(480.dp)
        }

    @Test
    fun opensFullScreen() =
        runComposeUiTest {
            val _ = show(FakeRenderer(DiagramResult.Drawn(200, 100)))

            onNodeWithContentDescription("Diagram").performClick()
            onNodeWithTag("図 true").assertExists()

            onNodeWithContentDescription("Close").performClick()
            onNodeWithTag("図 true").assertDoesNotExist()
        }

    @Test
    fun showsSourceWhenDrawingFails() =
        runComposeUiTest {
            val renderer = FakeRenderer(DiagramResult.Failed)
            val actions = show(renderer)
            onNodeWithText(SOURCE).assertExists()

            renderer.result = DiagramResult.Drawn(200, 100)
            actions.retry()

            onNodeWithText(SOURCE).assertDoesNotExist()
        }

    /** 描けた図の大きさは、読み直しても残す */
    @Test
    fun keepsSizeAfterReloading() =
        runComposeUiTest {
            val actions = show(FakeRenderer(DiagramResult.Drawn(200, 100)))

            actions.retry()

            assertEquals(DiagramResult.Drawn(200, 100), actions.diagrams[SOURCE])
        }

    /** ビルドが、npm から取り出した Mermaid とライセンスをアプリに入れていることも確かめる */
    @Test
    fun readsEveryFileOfPage() =
        runTest {
            val html = file("index.html")
            val references = Reference.findAll(html).map { it.groupValues[1] }.toList()

            assertEquals(2, references.size)
            assertTrue(references.all { file(it).isNotEmpty() })
            assertTrue("mermaid" in file("mermaid.min.js"))
            assertTrue("The MIT License" in Res.readBytes(LICENSE).decodeToString())
        }

    private suspend fun file(name: String) =
        checkNotNull(DiagramPage.fileOf("${DiagramPage.ORIGIN}/$name")) { name }.read().decodeToString()

    private fun ComposeUiTest.show(renderer: DiagramRenderer): MarkdownActions {
        val actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers(renderer))
        val blocks =
            readMarkdown("""<section data-type="mermaid"><div data-plain="$SOURCE"></div></section>""")
        setContent { OctavoTheme { MarkdownView(blocks, actions) } }
        return actions
    }

    private class FakeRenderer(
        var result: DiagramResult,
    ) : DiagramRenderer {
        @Composable
        override fun Diagram(
            request: DiagramRequest,
            isZoomable: Boolean,
            onResult: (DiagramResult) -> Unit,
            modifier: Modifier,
        ) {
            Box(modifier.testTag("図 $isZoomable"))
            val currentOnResult by rememberUpdatedState(onResult)
            LaunchedEffect(request) { currentOnResult(result) }
        }
    }

    private companion object {
        const val SOURCE = "graph TD"
        const val LICENSE = "files/diagram/mermaid-LICENSE.txt"
        val Reference = Regex("""(?:src="|url\()([^")]+)""")
    }
}
