package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Mermaid の図を描く部品。OS の Web の表示に [DiagramPage] を読ませて描く */
interface DiagramRenderer {
    /**
     * [request] の図を、[modifier] の大きさいっぱいに描く。
     *
     * [isZoomable] が false なら、指の操作を受けない。[onResult] は、図の大きさが分かったときか、描けなかったときに呼ばれる。
     */
    @Composable
    fun Diagram(
        request: DiagramRequest,
        isZoomable: Boolean,
        onResult: (DiagramResult) -> Unit,
        modifier: Modifier,
    )
}
