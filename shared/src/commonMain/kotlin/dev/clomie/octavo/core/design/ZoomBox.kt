package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 中身を、2 本の指か [tapZoom] の操作で広げ、引いて動かす。
 *
 * 中身に押せるものがあるときは、その動作を [SingleTap] で実行する。
 */
@Composable
internal fun ZoomBox(
    modifier: Modifier = Modifier,
    content: @Composable (SingleTap) -> Unit,
) {
    val zoom = remember { Zoom() }
    val scope = rememberCoroutineScope()
    val timeout = LocalViewConfiguration.current.doubleTapTimeoutMillis
    val singleTap = remember(scope, timeout) { SingleTap(scope, timeout) }
    Box(
        modifier
            .clipToBounds()
            .tapZoom(zoom, onSecondTap = singleTap::cancel)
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
    ) { content(singleTap) }
}

/** 拡大するために 2 回押したときに、中身の 1 回目の動作を取り消す */
@Stable
internal class SingleTap(
    private val scope: CoroutineScope,
    private val timeoutMillis: Long,
) {
    private var waiting: Job? = null

    /** 2 回目が来ないと決まってから、[action] を実行する */
    fun run(action: () -> Unit) {
        waiting?.cancel()
        waiting =
            scope.launch {
                delay(timeoutMillis)
                action()
            }
    }

    fun cancel() {
        waiting?.cancel()
    }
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
