package dev.clomie.octavo.feature.run

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.design.FullScreenDialog
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ZoomBox
import kotlin.time.Instant

/** 画面の幅に収まらない流れ図を、横に送って見せる */
@Composable
internal fun JobGraphItem(
    graph: JobGraph,
    now: Instant,
    onOpen: (Job) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        JobGraphView(
            graph,
            now,
            onOpen,
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}

/** 流れ図の全体を、画面に収まる大きさで見せる。拡大して動かせる */
@Composable
internal fun JobGraphDialog(
    graph: JobGraph,
    now: Instant,
    onOpen: (Job) -> Unit,
    onClose: () -> Unit,
) = FullScreenDialog(onClose) {
    ZoomBox(Modifier.fillMaxSize()) { singleTap ->
        // 閉じるボタンの下から見せる
        JobGraphView(
            graph,
            now,
            onOpen,
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(start = 12.dp, top = 48.dp, end = 12.dp, bottom = 12.dp)
                .shrinkToFit(),
            onTap = singleTap::run,
        )
    }
}

@Composable
private fun JobGraphView(
    graph: JobGraph,
    now: Instant,
    onOpen: (Job) -> Unit,
    modifier: Modifier = Modifier,
    /** 行を押したときの動作を実行する */
    onTap: (() -> Unit) -> Unit = { it() },
) {
    val color = OctavoTheme.colors.subtle
    val boxes = graph.boxes
    var placed by remember { mutableStateOf<PlacedGraph?>(null) }
    var opened by rememberSaveable { mutableStateOf(emptyList<String>()) }
    Layout(
        content = {
            boxes.forEach { box ->
                val isOpen = box.id in opened
                JobBoxView(
                    box,
                    isOpen,
                    now,
                    onOpen = { job -> onTap { onOpen(job) } },
                    onToggle = { onTap { opened = if (isOpen) opened - box.id else opened + box.id } },
                )
            }
        },
        modifier = modifier.drawBehind { placed?.lines?.forEach { drawLine(it, color) } },
    ) { measurables, _ ->
        val placeables = measureBoxes(graph, measurables)
        val result = graph.place(placeables.mapValues { (_, it) -> IntSize(it.width, it.height) }, graphSpacing())
        placed = result
        layout(result.size.width, result.size.height) {
            placeables.forEach { (id, placeable) -> placeable.place(result.boxes.getValue(id)) }
        }
    }
}

/** 同じ列の箱を、いちばん長い名前に合わせた同じ幅にする */
private fun MeasureScope.measureBoxes(
    graph: JobGraph,
    measurables: List<Measurable>,
): Map<String, Placeable> {
    val rest = measurables.iterator()
    return buildMap {
        graph.columns.forEach { column ->
            val views = column.associate { it.id to rest.next() }
            val width =
                views.values.maxOf { it.naturalWidth() }.coerceIn(MinBoxWidth.roundToPx(), MaxBoxWidth.roundToPx())
            views.forEach { (id, view) -> put(id, view.measure(Constraints.fixedWidth(width))) }
        }
    }
}

private fun IntrinsicMeasurable.naturalWidth() = maxIntrinsicWidth(Constraints.Infinity)

private fun Density.graphSpacing() =
    GraphSpacing(
        betweenColumns = 30.dp.roundToPx(),
        betweenBoxes = 12.dp.roundToPx(),
        lane = 8.dp.roundToPx(),
    )

/** 線の両端に点を付ける */
private fun DrawScope.drawLine(
    line: GraphLine,
    color: Color,
) {
    val points = line.points
    val path = Path()
    path.moveTo(points.first().x.toFloat(), points.first().y.toFloat())
    points.zipWithNext().forEachIndexed { index, (from, to) ->
        // 列の間は曲線で、通り道はまっすぐ結ぶ
        if (index % 2 == 0) path.curveTo(from, to) else path.lineTo(to.x.toFloat(), to.y.toFloat())
    }
    drawPath(path, color, style = Stroke(1.5.dp.toPx()))
    listOf(points.first(), points.last()).forEach {
        drawCircle(color, radius = 3.dp.toPx(), center = Offset(it.x.toFloat(), it.y.toFloat()))
    }
}

private fun Path.curveTo(
    from: IntOffset,
    to: IntOffset,
) {
    val middle = (from.x + to.x) / 2f
    cubicTo(middle, from.y.toFloat(), middle, to.y.toFloat(), to.x.toFloat(), to.y.toFloat())
}

/** 中身が枠より大きければ、縦横の比を保って枠に収まるまで縮め、中央に置く */
private fun Modifier.shrinkToFit(): Modifier =
    layout { measurable, constraints ->
        val content = measurable.measure(Constraints())
        val frame = IntSize(constraints.maxWidth, constraints.maxHeight)
        val scale = minOf(1f, frame.width.toFloat() / content.width, frame.height.toFloat() / content.height)
        layout(frame.width, frame.height) {
            content.placeWithLayer((frame.width - content.width) / 2, (frame.height - content.height) / 2) {
                scaleX = scale
                scaleY = scale
            }
        }
    }

private val MinBoxWidth = 112.dp
private val MaxBoxWidth = 220.dp
