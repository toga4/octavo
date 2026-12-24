package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt

/** 2 本の指で広げた割合に合わせて、[size] を変える */
@Composable
fun Modifier.pinchToResize(
    size: Int,
    onResize: (Int) -> Unit,
): Modifier {
    val currentSize by rememberUpdatedState(size)
    val currentOnResize by rememberUpdatedState(onResize)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val initialSize = currentSize
            var zoom = 1f
            do {
                // 一覧のスクロールより先に受け取り、2 本目の指が触れている間はスクロールさせない
                val event = awaitPointerEvent(PointerEventPass.Initial)
                // 範囲のつまみを引いているときのように、外側が指を受け取っていれば、拡大しない
                if (event.changes.count { it.pressed } > 1 && event.changes.none { it.isConsumed }) {
                    zoom *= event.calculateZoom()
                    currentOnResize((initialSize * zoom).roundToInt())
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}
