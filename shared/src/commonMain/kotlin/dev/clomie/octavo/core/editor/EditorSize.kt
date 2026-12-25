package dev.clomie.octavo.core.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 文を書く欄の高さ。
 *
 * 何もしなければ、文に合わせて高くなる。後ろの画面も読めるように、使える高さの一部で止め、続きは欄の中で送る。
 * 上の端を引くと、指に付いて変わる。いちばん上まで引いて離すか、ボタンを押すと、使える高さいっぱいに広がる。
 *
 * @param minHeight 引いて縮められる、いちばん低い高さ (px)
 * @param snapDistance いちばん上からこの距離 (px) までに離すと、広げる
 */
@Stable
class EditorSize(
    private val minHeight: Float,
    private val snapDistance: Float,
    isExpanded: Boolean = false,
) {
    /** 使える高さいっぱいに広げている */
    var isExpanded by mutableStateOf(isExpanded)
        private set

    /** 引いて決めた高さ (px)。引いていなければ null */
    private var dragged by mutableStateOf<Float?>(null)

    /** 文が短くても、決めた高さまで欄を伸ばす */
    val isFixed: Boolean get() = isExpanded || dragged != null

    private var measuredHeight = 0f
    private var measuredSpace = 0f

    /** 広げるか、文に合わせた高さに戻す */
    fun toggle() {
        isExpanded = !isExpanded
        dragged = null
    }

    /** 上の端を [distance] (px) だけ上へ引く。負の値は、下へ引く */
    fun drag(distance: Float) {
        // 広げた欄は、それより上へ動かせない
        if (isExpanded && distance >= 0) return
        val height = (dragged ?: measuredHeight) + distance
        isExpanded = false
        dragged = height.coerceAtMost(measuredSpace).coerceAtLeast(minHeight)
    }

    /** 引いていた指を離す */
    fun release() {
        val height = dragged ?: return
        if (height < measuredSpace - snapDistance) return
        isExpanded = true
        dragged = null
    }

    /** 使える高さが [space] (px) のときの、欄の高さの範囲 */
    internal fun heightsIn(space: Int): IntRange {
        val fixed = if (isExpanded) space else dragged?.roundToInt()?.coerceAtMost(space)
        if (fixed != null) return fixed..fixed
        val highest = (space * NATURAL_SHARE).coerceAtLeast(minHeight).roundToInt()
        return 0..highest.coerceAtMost(space)
    }

    internal fun measured(
        height: Int,
        space: Int,
    ) {
        measuredHeight = height.toFloat()
        measuredSpace = space.toFloat()
    }

    private companion object {
        /** 文に合わせて高くなる欄が、使える高さのうち占めてよい割合 */
        const val NATURAL_SHARE = 0.4f
    }
}

/** [isExpanded] なら、初めから使える高さいっぱいに広げる */
@Composable
fun rememberEditorSize(isExpanded: Boolean = false): EditorSize {
    val density = LocalDensity.current
    val create = { wasExpanded: Boolean ->
        with(density) { EditorSize(MIN_HEIGHT.toPx(), SNAP_DISTANCE.toPx(), wasExpanded) }
    }
    return rememberSaveable(density, saver = Saver({ it.isExpanded }, create)) { create(isExpanded) }
}

/** 欄の高さを [size] に合わせる */
internal fun Modifier.editorHeight(size: EditorSize): Modifier =
    layout { measurable, constraints ->
        val space = constraints.maxHeight
        val heights = size.heightsIn(space)
        val placeable = measurable.measure(constraints.copy(minHeight = heights.first, maxHeight = heights.last))
        size.measured(placeable.height, space)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/** 2 行の文と、その下のボタンが入る高さ */
private val MIN_HEIGHT = 90.dp
private val SNAP_DISTANCE = 48.dp
