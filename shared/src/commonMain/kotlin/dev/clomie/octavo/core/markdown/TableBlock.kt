package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoTheme

/**
 * 表。
 *
 * 画面の幅に収まるまで、長いセルから折り返す。
 * それでも収まらなければ、横に送って読む。
 */
@Composable
internal fun TableBlock(
    table: MarkdownBlock.Table,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.body.copy(fontSize = 12.sp, lineHeight = 18.sp)
    val columns = table.rows.maxOfOrNull { it.size } ?: return
    // 送る中身は幅の制限を受け取れないため、外側で測った幅を渡す
    val available = remember { mutableIntStateOf(0) }
    Layout(
        content = {
            table.rows.forEachIndexed { index, row ->
                repeat(columns) { column ->
                    val cell = row.getOrNull(column)
                    val isStriped = index % 2 == 0 && index > 0
                    Box(
                        Modifier
                            .background(if (isStriped) colors.surface else colors.background)
                            .border(0.5.dp, colors.line)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        if (cell != null) {
                            val weight = if (cell.isHeader) FontWeight.SemiBold else FontWeight.Normal
                            Blocks(cell.content, style.copy(fontWeight = weight), actions)
                        }
                    }
                }
            }
        },
        modifier =
            Modifier
                .layout { measurable, constraints ->
                    available.intValue = constraints.maxWidth
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }.horizontalScroll(rememberScrollState())
                .border(0.5.dp, colors.line),
    ) { measurables, _ -> measureTable(measurables, columns, available.intValue) }
}

private fun MeasureScope.measureTable(
    cells: List<Measurable>,
    columns: Int,
    available: Int,
): MeasureResult {
    val widths = columnWidths(cells, columns, available)
    val rows =
        cells.chunked(columns).map { row ->
            val height = row.withIndex().maxOf { (column, cell) -> cell.maxIntrinsicHeight(widths[column]) }
            row.mapIndexed { column, cell -> cell.measure(Constraints.fixed(widths[column], height)) }
        }
    return layout(widths.sum(), rows.sumOf { it.first().height }) {
        var y = 0
        for (row in rows) {
            var x = 0
            for (cell in row) {
                cell.place(x, y)
                x += cell.width
            }
            y += row.first().height
        }
    }
}

/** ブラウザの表と同じく、折り返さない幅と、折り返した幅の間で、収まる幅を決める */
private fun Density.columnWidths(
    cells: List<IntrinsicMeasurable>,
    columns: Int,
    available: Int,
): List<Int> {
    val rows = cells.chunked(columns)
    val widest = List(columns) { column -> rows.maxOf { it[column].maxIntrinsicWidth(Constraints.Infinity) } }
    if (widest.sum() <= available) return widest
    // 日本語は 1 文字ずつ折り返せるため、縦に長くなりすぎないように、狭くする幅に限りを付ける
    val limit = MinColumnWidth.roundToPx()
    val narrowest =
        List(columns) { column ->
            maxOf(minOf(widest[column], limit), rows.maxOf { it[column].minIntrinsicWidth(Constraints.Infinity) })
        }
    val spare = available - narrowest.sum()
    if (spare <= 0) return narrowest
    val flexible = widest.sum() - narrowest.sum()
    return List(columns) { narrowest[it] + ((widest[it] - narrowest[it]).toLong() * spare / flexible).toInt() }
}

private val MinColumnWidth = 88.dp
