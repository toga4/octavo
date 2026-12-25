package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/** 中身を、2 本の指か [tapZoom] の操作で広げ、引いて動かす */
@Composable
internal fun ZoomBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val zoom = remember { Zoom() }
    Box(
        modifier
            .clipToBounds()
            .tapZoom(zoom)
            .pointerInput(zoom) {
                detectTransformGestures { center, pan, factor, _ ->
                    zoom.zoomTo(zoom.scale * factor, center, size)
                    zoom.moveBy(pan, size)
                }
            }.graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            },
    ) { content() }
}

/** 拡大の倍率と、中央からのずれ */
@Stable
internal class Zoom : Zoomable {
    override var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    override fun zoomTo(
        target: Float,
        position: Offset,
        size: IntSize,
    ) {
        val next = target.coerceIn(1f, MAX_SCALE)
        val fromCenter = position - size.center()
        offset = fromCenter - (fromCenter - offset) * (next / scale)
        scale = next
        moveBy(Offset.Zero, size)
    }

    /** 端より先が見えない範囲で動かす */
    fun moveBy(
        distance: Offset,
        size: IntSize,
    ) {
        val limit = size.center() * (scale - 1f)
        offset =
            Offset(
                (offset.x + distance.x).coerceIn(-limit.x, limit.x),
                (offset.y + distance.y).coerceIn(-limit.y, limit.y),
            )
    }

    private fun IntSize.center() = Offset(width / 2f, height / 2f)
}

private const val MAX_SCALE = 8f
