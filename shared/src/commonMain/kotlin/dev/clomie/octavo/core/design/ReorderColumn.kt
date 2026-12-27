package dev.clomie.octavo.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * 長押ししてから上下に引くと、並べ替えられる一覧。離すと、動かした先を [onMove] に渡す。
 *
 * 引いた長さから動かす先を決めるため、[row] は、どれも同じ高さで描く。
 * [row] は、渡した Modifier を、行を押す操作と同じ要素に付ける。別の要素に付けると、読み上げのメニューに、動かす操作が出ない。
 */
@Composable
fun <T : Any> ReorderColumn(
    items: List<T>,
    keyOf: (T) -> Any,
    canMove: Boolean,
    onMove: (item: T, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (T, Modifier) -> Unit,
) {
    // 離してから、[items] が新しい並びになるまでの間も、動かした後の並びを見せる
    var moved by remember(items) { mutableStateOf<List<T>?>(null) }
    val shown = moved ?: items
    val drag = remember { RowDrag() }
    val haptic = LocalHapticFeedback.current
    // 引く操作は、始めたときの値を持ち続ける。一覧が変わった後も、今の件数で動かす先を決める
    val last by rememberUpdatedState(shown.lastIndex)
    val drop by rememberUpdatedState { item: T, target: Int ->
        val to = target.coerceAtMost(shown.lastIndex)
        if (item in shown && to != shown.indexOf(item)) {
            moved = shown.move(item, to)
            onMove(item, to)
        }
    }
    Column(modifier) {
        shown.forEachIndexed { index, item ->
            key(keyOf(item)) {
                val position by rememberUpdatedState(index)
                val current by rememberUpdatedState(item)
                val gesture =
                    if (canMove) {
                        Modifier.pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.start(position, last, size.height)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag.moveBy(amount.y)
                                },
                                onDragEnd = {
                                    val to = drag.to
                                    drag.stop()
                                    drop(current, to)
                                },
                                onDragCancel = drag::stop,
                            )
                        }
                    } else {
                        Modifier
                    }
                Box(
                    // 行と一緒に動く座標で指を測ると、引いた長さが短くなる。そのため、動かすより外側で測る
                    gesture.placeIn(drag, index),
                ) {
                    row(
                        item,
                        Modifier.semantics {
                            if (canMove) customActions = moves(index, shown.lastIndex) { drop(item, it) }
                        },
                    )
                }
            }
        }
    }
}

/** 引いている行は指に付いて動き、間にある行は、入る場所を空ける */
@Composable
private fun Modifier.placeIn(
    drag: RowDrag,
    index: Int,
): Modifier {
    val isHeld = drag.from == index
    val gap by animateFloatAsState(if (isHeld) 0f else drag.gapAt(index))
    val background = if (isHeld) OctavoTheme.colors.raised else Color.Transparent
    return zIndex(if (isHeld) 1f else 0f)
        .graphicsLayer {
            translationY =
                when {
                    isHeld -> drag.offset
                    drag.from == null -> 0f
                    else -> gap
                }
        }.background(background)
}

/** 引いている行の、元の位置と、引いた長さ */
private class RowDrag {
    /** 引いている行の位置。引いていなければ null */
    var from by mutableStateOf<Int?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var last = 0
    private var height = 1

    /** 今離したときに入る位置 */
    val to: Int get() = from?.let { (it + (offset / height).roundToInt()).coerceIn(0, last) } ?: 0

    fun start(
        index: Int,
        last: Int,
        height: Int,
    ) {
        this.last = last
        this.height = height.coerceAtLeast(1)
        offset = 0f
        from = index
    }

    /** 一覧の外までは動かさない */
    fun moveBy(amount: Float) {
        val index = from ?: return
        offset = (offset + amount).coerceIn(-index * height.toFloat(), (last - index) * height.toFloat())
    }

    fun stop() {
        from = null
    }

    fun gapAt(index: Int): Float {
        val from = from ?: return 0f
        return when (index) {
            in from + 1..to -> -height.toFloat()
            in to..<from -> height.toFloat()
            else -> 0f
        }
    }
}

/** 引く操作のできない利用者が、読み上げのメニューから動かす操作 */
private fun moves(
    index: Int,
    last: Int,
    onMove: (to: Int) -> Unit,
): List<CustomAccessibilityAction> {
    fun action(
        label: String,
        to: Int,
    ) = CustomAccessibilityAction(label) {
        onMove(to)
        true
    }
    return listOfNotNull(
        action("Move up", index - 1).takeIf { index > 0 },
        action("Move down", index + 1).takeIf { index < last },
    )
}

/** [item] を [to] の位置に動かした一覧 */
fun <T> List<T>.move(
    item: T,
    to: Int,
): List<T> = toMutableList().apply { remove(item) }.apply { add(to, item) }
