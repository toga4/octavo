package dev.clomie.octavo.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 行を滑らせたときに起きること */
class SwipeAction(
    internal val glyph: Glyph,
    internal val label: String,
    internal val color: Color,
    /** 行が一覧から消える。元の位置に戻さず、滑らせた向きへ画面の外まで送る */
    internal val removesRow: Boolean,
    internal val onSwipe: () -> Unit,
)

/**
 * 横に滑らせて操作する行。[toRight] と [toLeft] は、その向きで起きること。null の向きには滑らない。
 *
 * 決まった距離まで滑らせてから離したときにだけ操作し、手前で離せば元に戻す。
 * 読み上げでは滑らせられないため、同じ操作を [content] に渡す Modifier に付ける。
 */
@Composable
fun SwipeRow(
    toRight: SwipeAction?,
    toLeft: SwipeAction?,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val reach = with(LocalDensity.current) { Reach.toPx() }
    val action = if (offset.value > 0) toRight else toLeft.takeIf { offset.value < 0 }
    val isReached = abs(offset.value) >= reach
    ReachedEffect(isReached)
    val currentAction by rememberUpdatedState(action.takeIf { isReached })
    val drag =
        rememberDraggableState { delta ->
            val least = if (toLeft == null) 0f else -width.toFloat()
            val most = if (toRight == null) 0f else width.toFloat()
            // 指に遅れないように、その場で動かす
            val _ =
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    offset.snapTo((offset.value + delta).coerceIn(least, most))
                }
        }
    val settle: suspend () -> Unit = {
        val chosen = currentAction
        if (chosen?.removesRow == true) {
            val _ = offset.animateTo(if (offset.value > 0) width.toFloat() else -width.toFloat())
            chosen.onSwipe()
        } else {
            chosen?.onSwipe()
            val _ = offset.animateTo(0f)
        }
    }
    // 左右に同じ操作を選んでいれば、読み上げの操作には 1 つだけ出す
    val actions =
        listOfNotNull(toRight, toLeft)
            .distinctBy { it.label }
            .map { CustomAccessibilityAction(it.label) { it.run() } }
    Box(modifier.onSizeChanged { width = it.width }.clipToBounds()) {
        if (action != null) SwipeSign(action, isReached, isLeft = offset.value > 0, Modifier.matchParentSize())
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(OctavoTheme.colors.background)
                .draggable(
                    drag,
                    Orientation.Horizontal,
                    enabled = toRight != null || toLeft != null,
                    onDragStopped = { settle() },
                ),
        ) { content(Modifier.semantics { customActions = actions }) }
    }
}

private fun SwipeAction.run(): Boolean {
    onSwipe()
    return true
}

/** 離すと操作する所まで来たことを、指に伝える */
@Composable
private fun ReachedEffect(isReached: Boolean) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(isReached, haptics) {
        if (isReached) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
    }
}

/** 行の後ろに見せる、離すと起きること。離しても何も起きない間は、色を付けない */
@Composable
private fun SwipeSign(
    action: SwipeAction,
    isReached: Boolean,
    isLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val tint = if (isReached) colors.background else colors.subtle
    Box(
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd,
        modifier = modifier.background(if (isReached) action.color else colors.raised).padding(horizontal = 18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(action.glyph, null, size = 17.dp, tint = tint, strokeWidth = 2.4f)
            Text(action.label, style = OctavoTheme.type.label, color = tint)
        }
    }
}

/** 操作するまでに滑らせる距離 */
private val Reach = 96.dp
