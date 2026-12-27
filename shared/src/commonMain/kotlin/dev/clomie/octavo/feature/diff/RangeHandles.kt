package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import dev.clomie.octavo.core.design.OctavoTheme

/** 選んだ範囲の端のつまみを引いている間の状態 */
@Stable
internal class HandleDrag {
    /** 引いているつまみ。引いていなければ null */
    var edge: SelectionEdge? by mutableStateOf(null)
        private set

    /** 指の位置。一覧の中の座標 (px) */
    var finger = Offset.Zero
        private set

    private var lastRow: String? = null

    fun start(
        edge: SelectionEdge,
        finger: Offset,
    ) {
        this.edge = edge
        this.finger = finger
        lastRow = null
    }

    fun stop() {
        edge = null
    }

    /** 指を [position] へ動かし、指の下の行が変わっていたら、つまみを [onMove] で動かす */
    fun follow(
        position: Offset,
        handles: RangeHandles,
        onMove: (SelectionEdge, String) -> Unit,
    ) {
        finger = position
        val edge = edge ?: return
        val row = handles.rowAt(position.y) ?: return
        if (row == lastRow) return
        lastRow = row
        onMove(edge, row)
    }
}

/** 選んだ範囲の端のつまみ。[center] に描き、[zone] に触れると引ける。どちらも一覧の中の座標 (px) */
internal class HandleSpot(
    val center: Offset,
    val zone: Rect,
)

/**
 * 選んだ範囲の左上と右下の角にある、つまみの位置と、引いたときの行の求め方。
 *
 * つまみは一覧の項目の外に置く。項目の中に置くと、次の行の背景に隠れ、スクロールで項目が消えたときに引く操作が途切れる。
 * 位置は、画面に出ている一覧の項目から毎回求める。
 */
@Stable
internal class RangeHandles(
    private val listState: DiffListState,
    private val density: Density,
    private val selection: () -> LineSelection?,
    private val sections: () -> List<DiffSection>,
) {
    val drag get() = listState.drag

    /** [edge] のつまみの位置。端の行が画面に出ていないときと、ファイルの見出しの下に隠れるときは null を返す */
    fun spot(edge: SelectionEdge): HandleSpot? {
        val current = selection() ?: return null
        val sections = sections()
        val file = sections.findFile(current.path) ?: return null
        val key = if (edge == SelectionEdge.First) current.first else current.last
        val header = sections.indexOfHeader(file)
        val item = listState.lazy.layoutInfo.itemAt(header + (file.offsetOfRow(key) ?: return null)) ?: return null
        val info = listState.lazy.layoutInfo
        val y =
            when (edge) {
                SelectionEdge.First -> item.offset.toFloat()
                SelectionEdge.Last -> item.offset + (listState.lineHeightOf(key) ?: item.size).toFloat()
            }
        if (y < headerBottom(header) || y > info.viewportSize.height) return null
        return with(density) {
            val inset = HANDLE_INSET.toPx()
            val zone = HANDLE_ZONE.toPx()
            val outside = ZONE_OUTSIDE.toPx()
            val width = info.viewportSize.width.toFloat()
            when (edge) {
                SelectionEdge.First -> {
                    HandleSpot(Offset(inset, y), Rect(0f, y - outside, zone, y - outside + zone))
                }

                SelectionEdge.Last -> {
                    HandleSpot(Offset(width - inset, y), Rect(width - zone, y + outside - zone, width, y + outside))
                }
            }
        }
    }

    /** 一覧の中の座標 [position] にあるつまみ */
    fun grabbedEdge(position: Offset): SelectionEdge? =
        SelectionEdge.entries.firstOrNull { spot(it)?.zone?.contains(position) == true }

    /**
     * 一覧の縦の位置 [y] にある行の名前。
     *
     * ファイルの見出しの下に隠れた位置は、その下の行とみなす。
     * 選んだファイルの外の項目は、選んだファイルの先頭か末尾の行とみなす。
     */
    fun rowAt(y: Float): String? {
        val current = selection() ?: return null
        val sections = sections()
        val file = sections.findFile(current.path) ?: return null
        val rows = file.state.content.rows
        if (rows.isEmpty()) return null
        val header = sections.indexOfHeader(file)
        val items = listState.lazy.layoutInfo.visibleItemsInfo
        val position = y.coerceAtLeast(headerBottom(header))
        val item =
            items.firstOrNull { position >= it.offset && position < it.offset + it.size }
                ?: if (position < (items.firstOrNull()?.offset ?: 0)) items.firstOrNull() else items.lastOrNull()
        val first = header + (file.offsetOfRow(rows.first().key) ?: return null)
        return rows[((item ?: return null).index - first).coerceIn(rows.indices)].key
    }

    /** 指が一覧の端に近いときの、自動で送る速さ (px/秒)。下へ送るときが正 */
    fun scrollSpeed(y: Float): Float {
        val sections = sections()
        val file = selection()?.let { sections.findFile(it.path) } ?: return 0f
        val edge = with(density) { AUTO_SCROLL_EDGE.toPx() }
        val top = headerBottom(sections.indexOfHeader(file)) + edge
        val bottom = listState.lazy.layoutInfo.viewportSize.height - edge
        val max = with(density) { AUTO_SCROLL_SPEED.toPx() }
        return when {
            y < top -> -((top - y) / edge).coerceAtMost(AUTO_SCROLL_OVERSHOOT) * max
            y > bottom -> ((y - bottom) / edge).coerceAtMost(AUTO_SCROLL_OVERSHOOT) * max
            else -> 0f
        }
    }

    suspend fun scrollBy(delta: Float) {
        listState.lazy.scrollBy(delta)
    }

    /** 見出しが画面の上に貼り付いているときの、見出しの下の端 */
    private fun headerBottom(header: Int): Float {
        val item = listState.lazy.layoutInfo.itemAt(header) ?: return 0f
        return (item.offset + item.size).coerceAtLeast(0).toFloat()
    }

    private fun LazyListLayoutInfo.itemAt(index: Int) = visibleItemsInfo.firstOrNull { it.index == index }
}

@Composable
internal fun rememberRangeHandles(
    listState: DiffListState,
    selection: LineSelection?,
    sections: List<DiffSection>,
): RangeHandles {
    val density = LocalDensity.current
    val currentSelection by rememberUpdatedState(selection)
    val currentSections by rememberUpdatedState(sections)
    return remember(listState, density) {
        RangeHandles(listState, density, { currentSelection }, { currentSections })
    }
}

/**
 * 範囲の端のつまみを引く操作を、一覧に付ける。
 *
 * 一覧のスクロールと 2 本指の拡大より先に、指が動いた時点で受け取る。
 * 触れただけなら何もせず、行のタップを通す。
 */
@Composable
internal fun Modifier.dragRangeHandles(
    handles: RangeHandles,
    onMove: (SelectionEdge, String) -> Unit,
): Modifier {
    val currentOnMove by rememberUpdatedState(onMove)
    return pointerInput(handles) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val edge = handles.grabbedEdge(down.position) ?: return@awaitEachGesture
            try {
                dragHandle(down, edge, handles) { moved, row -> currentOnMove(moved, row) }
            } finally {
                handles.drag.stop()
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.dragHandle(
    down: PointerInputChange,
    edge: SelectionEdge,
    handles: RangeHandles,
    onMove: (SelectionEdge, String) -> Unit,
) {
    var isDragging = false
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed || (!isDragging && change.isConsumed)) return
        if (!isDragging) {
            // 2 本目の指が触れたら、2 本指の拡大に任せる
            if (event.changes.count { it.pressed } > 1) return
            if ((change.position - down.position).getDistance() <= viewConfiguration.touchSlop) continue
            isDragging = true
            handles.drag.start(edge, change.position)
        }
        // 引いている間は、一覧のスクロールと 2 本指の拡大を止める
        event.changes.forEach { it.consume() }
        handles.drag.follow(change.position, handles, onMove)
    }
}

/** 指が一覧の端にあるあいだ、指を動かさなくても一覧を送り、指の下の行まで範囲を動かし続ける */
@Composable
internal fun AutoScrollWhileDragging(
    handles: RangeHandles,
    onMove: (SelectionEdge, String) -> Unit,
) {
    val isDragging = handles.drag.edge != null
    val currentOnMove by rememberUpdatedState(onMove)
    LaunchedEffect(isDragging) {
        if (!isDragging) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val speed = handles.scrollSpeed(handles.drag.finger.y)
            if (speed != 0f) {
                handles.scrollBy(speed * (now - previous) / NANOS_PER_SECOND)
                handles.drag.follow(handles.drag.finger, handles, currentOnMove)
            }
            previous = now
        }
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000f

/** 触れる範囲の一辺 */
private val HANDLE_ZONE = 48.dp

/** 範囲の角から、触れる範囲が外側へはみ出す長さ。隣の行のタップを奪いすぎないように、この長さに抑える */
private val ZONE_OUTSIDE = 36.dp

/** 画面の端から、つまみの中心までの長さ */
private val HANDLE_INSET = 9.dp

/** 一覧の端から、自動で送り始めるまでの長さ */
private val AUTO_SCROLL_EDGE = 64.dp
private val AUTO_SCROLL_SPEED = 700.dp
private const val AUTO_SCROLL_OVERSHOOT = 1.5f

/** 一覧に重ねて、選んだ範囲の両端のつまみを描く。引く操作は [dragRangeHandles] が受ける */
@Composable
internal fun RangeHandleMarks(
    handles: RangeHandles,
    onStep: (SelectionEdge, Int) -> Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        for (edge in SelectionEdge.entries) {
            val isShown by remember(handles, edge) { derivedStateOf { handles.spot(edge) != null } }
            if (isShown) HandleMark(edge, handles, onStep)
        }
    }
}

@Composable
private fun HandleMark(
    edge: SelectionEdge,
    handles: RangeHandles,
    onStep: (SelectionEdge, Int) -> Boolean,
) {
    val colors = OctavoTheme.colors
    val name = if (edge == SelectionEdge.First) "Start of range" else "End of range"
    Box(
        Modifier
            .offset {
                handles
                    .spot(edge)
                    ?.zone
                    ?.topLeft
                    ?.round() ?: IntOffset.Zero
            }.size(HANDLE_ZONE)
            .drawBehind {
                val spot = handles.spot(edge) ?: return@drawBehind
                val center = spot.center - spot.zone.topLeft
                val radius = (if (handles.drag.edge == edge) 8.dp else 6.dp).toPx()
                drawCircle(colors.background, radius + 2.dp.toPx(), center)
                drawCircle(colors.mark, radius, center)
            }.semantics {
                contentDescription = name
                customActions =
                    listOf(
                        CustomAccessibilityAction("Up one line") { onStep(edge, -1) },
                        CustomAccessibilityAction("Down one line") { onStep(edge, 1) },
                    )
            },
    )
}
