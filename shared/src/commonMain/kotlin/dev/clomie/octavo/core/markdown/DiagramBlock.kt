package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.FullScreenDialog
import dev.clomie.octavo.core.design.OctavoTheme

/** Mermaid の図。押すと全画面で拡大する。描けなければ、元の文を見せる */
@Composable
internal fun DiagramBlock(
    diagram: MarkdownBlock.Diagram,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    val source = diagram.code.source
    val renderer = actions.diagramRenderer
    val result = actions.diagrams[source]
    if (renderer == null || result == DiagramResult.Failed) {
        CodeBlock(diagram.code, actions)
        return
    }
    val request = remember(source, colors) { DiagramRequest(source, colors.toDiagramTheme()) }
    var isOpen by rememberSaveable(source) { mutableStateOf(false) }
    val onResult = { drawn: DiagramResult -> actions.diagrams[source] = drawn }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, colors.line, RoundedCornerShape(6.dp)),
    ) {
        renderer.Diagram(
            request,
            isZoomable = false,
            onResult = onResult,
            modifier = Modifier.padding(6.dp).diagramSize(result as? DiagramResult.Drawn),
        )
        // 図に重ねて指の操作を受け、本文の縦の送りとタブの切り替えを妨げない
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClickLabel = "Enlarge", role = Role.Button) { isOpen = true }
                .semantics { contentDescription = "Diagram" },
        )
    }
    if (isOpen) {
        FullScreenDialog(onClose = { isOpen = false }) {
            renderer.Diagram(request, isZoomable = true, onResult = onResult, modifier = Modifier.fillMaxSize())
        }
    }
}

/** 図の大きさ。画面の幅と一定の高さに収まるように、縦横の比を保って縮める */
private fun Modifier.diagramSize(drawn: DiagramResult.Drawn?): Modifier {
    // 大きさが分からない間は、仮の高さを空けておく
    if (drawn == null) return fillMaxWidth().height(PlaceholderHeight)
    val ratio = drawn.width.toFloat() / drawn.height
    return widthIn(max = minOf(drawn.width.toFloat(), MAX_HEIGHT * ratio).dp).fillMaxWidth().aspectRatio(ratio)
}

private val PlaceholderHeight = 160.dp

/** 縦に長い図でも、前後の文と一緒に見える高さ */
private const val MAX_HEIGHT = 480f
