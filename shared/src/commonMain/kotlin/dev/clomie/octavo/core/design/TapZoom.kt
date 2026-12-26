package dev.clomie.octavo.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

/** 倍率を変えて見せるもの */
internal interface Zoomable {
    /** 全体が枠に収まる大きさを 1 とした倍率 */
    val scale: Float

    /** 枠の中の [position] にある点を動かさずに、倍率を変える。[size] は枠の大きさである */
    fun zoomTo(
        target: Float,
        position: Offset,
        size: IntSize,
    )
}

/**
 * 1 本の指で、[zoomable] の倍率を変える。
 *
 * 2 回押すと、押した所を拡大し、もう一度 2 回押すと元に戻す。
 * 2 回目の指を離さずに動かすと、押した所を中心に、下へ動かした分だけ拡大し、上へ動かした分だけ縮小する。
 * [onSecondTap] は、2 回目に指が触れたときに呼ぶ。
 */
internal fun Modifier.tapZoom(
    zoomable: Zoomable,
    onSecondTap: () -> Unit = {},
): Modifier =
    pointerInput(zoomable, onSecondTap) {
        coroutineScope {
            var animation: Job? = null
            awaitEachGesture {
                val down = awaitSecondTap() ?: return@awaitEachGesture
                onSecondTap()
                animation?.cancel()
                if (!dragToZoom(down, zoomable)) {
                    val target = if (zoomable.scale > 1f) 1f else DOUBLE_TAP_SCALE
                    val frame = size
                    animation =
                        launch {
                            val _ =
                                Animatable(zoomable.scale).animateTo(target) {
                                    zoomable.zoomTo(value, down.position, frame)
                                }
                        }
                }
            }
        }
    }

/**
 * 続けて 2 回押すのを待ち、2 回目に指が触れたところを返す。1 回だけか、指を動かしたときは null を返す。
 *
 * 中身が先に指の操作を受け取ると、2 回目を中身が使う。そのため、中身に渡る前の [PointerEventPass.Initial] で読む。
 */
private suspend fun AwaitPointerEventScope.awaitSecondTap(): PointerInputChange? {
    val first = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: return null
        val isMoved = (change.position - first.position).getDistance() > viewConfiguration.touchSlop
        val isLong = change.uptimeMillis - first.uptimeMillis > viewConfiguration.longPressTimeoutMillis
        if (isMoved || isLong) return null
        if (!change.pressed) break
    }
    val second =
        withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
            awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
        }
    return second?.takeIf { (it.position - first.position).getDistance() < SameSpot.toPx() }
}

/** [down] の指が離れるまで、上下の動きで倍率を変える。動かさずに離したら false を返す。中身には、この指の操作を渡さない */
private suspend fun AwaitPointerEventScope.dragToZoom(
    down: PointerInputChange,
    zoomable: Zoomable,
): Boolean {
    down.consume()
    val start = zoomable.scale
    val slop = viewConfiguration.touchSlop
    var isDragging = false
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
        val change = event.changes.firstOrNull { it.id == down.id } ?: return isDragging
        val distance = change.position.y - down.position.y
        isDragging = isDragging || abs(distance) > slop
        if (isDragging) {
            // 動かし始めたときに倍率が飛ばないように、指のぶれとみなす分を引く
            val power = (distance - slop * distance.sign) / DoublingDistance.toPx()
            zoomable.zoomTo(start * 2f.pow(power), down.position, size)
        }
        if (!change.pressed) return isDragging
    }
}

private const val DOUBLE_TAP_SCALE = 2.5f

/** 倍率を 2 倍にする指の動き。親指の届く範囲で、全体から細部まで拡大できる長さにする */
private val DoublingDistance = 110.dp

/** 続けて押した 2 回が、同じ所を押したとみなす間隔。Android の決まりと同じ長さである */
private val SameSpot = 100.dp
