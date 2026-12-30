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
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.LineDisplay

@Composable
internal fun TableBlock(
    table: MarkdownBlock.Table,
    actions: MarkdownActions,
) = WideContent { display -> Cells(table, display, actions) }

/**
 * 表のセル。
 *
 * 横に送る表でも、長い文は読みやすい幅で折り返す。
 * 折り返す表は、画面の幅に収まるまで長いセルから狭くし、それでも収まらなければ横に送る。
 */
@Composable
private fun Cells(
    table: MarkdownBlock.Table,
    display: LineDisplay,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.body.copy(fontSize = 12.sp, lineHeight = 18.sp)
    val columns = table.rows.maxOfOrNull { it.size } ?: return
    val lead = LocalBodyLead.current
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
                            Lead(lead.next(table.separatorBefore(index, column, lead.separator))) {
                                Blocks(cell.content, style.copy(fontWeight = weight), actions)
                            }
                        }
                    }
                }
            }
        },
        modifier =
            Modifier
                .layout { measurable, constraints ->
                    // 折り返さない幅を調べるときは、幅の制限が無い。その値で書き換えると、測り直しが終わらない
                    if (constraints.hasBoundedWidth) available.intValue = constraints.maxWidth
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }.horizontalScroll(rememberScrollState())
                .border(0.5.dp, colors.line),
        measurePolicy = remember(columns, display) { TablePolicy(columns, display, available::intValue) },
    )
}

private class TablePolicy(
    private val columns: Int,
    private val display: LineDisplay,
    /** 送らずに見える幅 */
    private val available: () -> Int,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult =
        measureTable(measurables, columns, ColumnWidths(measurables, columns, this).of(display, available()))

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = ColumnWidths(measurables, columns, this).scrolled.sum()
}

private fun MeasureScope.measureTable(
    cells: List<Measurable>,
    columns: Int,
    widths: List<Int>,
): MeasureResult {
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

/** 表の列の幅 */
private class ColumnWidths(
    cells: List<IntrinsicMeasurable>,
    private val columns: Int,
    density: Density,
) {
    private val rows = cells.chunked(columns)

    /** どのセルも折り返さない幅 */
    private val widest = widthsOf { it.maxIntrinsicWidth(Constraints.Infinity) }

    /** 長い名前などの、折り返せない所の幅 */
    private val unbreakable = widthsOf { it.minIntrinsicWidth(Constraints.Infinity) }

    /** 横に送るときの幅 */
    val scrolled = atMost(with(density) { ReadableWidth.roundToPx() })

    // 日本語は 1 文字ずつ折り返せるため、縦に長くなりすぎないように、狭くする幅に限りを付ける
    private val narrowest = atMost(with(density) { MinColumnWidth.roundToPx() })

    fun of(
        display: LineDisplay,
        available: Int,
    ): List<Int> = if (display == LineDisplay.Scroll && scrolled.sum() > available) scrolled else fitted(available)

    /** ブラウザの表と同じく、折り返さない幅と、折り返した幅の間で、[available] に収まる幅を決める */
    private fun fitted(available: Int): List<Int> {
        if (widest.sum() <= available) return widest
        val spare = available - narrowest.sum()
        if (spare <= 0) return narrowest
        val flexible = widest.sum() - narrowest.sum()
        return List(columns) { narrowest[it] + ((widest[it] - narrowest[it]).toLong() * spare / flexible).toInt() }
    }

    private fun atMost(limit: Int) = List(columns) { maxOf(minOf(widest[it], limit), unbreakable[it]) }

    private fun widthsOf(width: (IntrinsicMeasurable) -> Int) =
        List(columns) { column -> rows.maxOf { width(it[column]) } }
}

/** 1 行に 3 文字は入る幅 */
private val MinColumnWidth = 56.dp

/** 文を読みやすい、1 行の長さ */
private val ReadableWidth = 240.dp
