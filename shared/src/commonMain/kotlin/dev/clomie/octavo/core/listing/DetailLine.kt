package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.LayoutScopeMarker
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** [ListRow] の題名の下に並べる項目の範囲 */
@LayoutScopeMarker
interface DetailScope {
    /** 場所が足りないときに、ほかの項目に場所を空けて省く。長くなる名前に付ける */
    fun Modifier.shrinkable(): Modifier
}

/**
 * 短い項目を左から並べ、[end] を 1 行目の右端に置く。
 *
 * 場所が足りなければ、[DetailScope.shrinkable] の項目を読める幅まで省き、それでも収まらない項目を次の行に送る。
 * 省いた数字が違う値に見えないように、ほかの項目は縮めない。
 */
@Composable
internal fun DetailLine(
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    details: @Composable DetailScope.() -> Unit,
) = Layout(listOf({ Details.details() }, end), modifier) { (items, ends), constraints ->
    val gap = Gap.roundToPx()
    val last = ends.singleOrNull()?.measure(Constraints())
    val width = (constraints.maxWidth - (last?.width?.plus(gap) ?: 0)).coerceAtLeast(0)
    val lines =
        items.map { DetailItem(it, MinShrunk.roundToPx()) }.intoLines(width, gap).map { line ->
            line.widthsWithin(width - gap * (line.size - 1)).zip(line) { size, item ->
                item.measurable.measure(Constraints(maxWidth = size))
            }
        }
    val heights = lines.map { line -> line.maxOf { it.height } }.ifEmpty { listOf(0) }.toMutableList()
    heights[0] = maxOf(heights[0], last?.height ?: 0)
    layout(constraints.maxWidth, heights.sum()) {
        var y = 0
        lines.forEachIndexed { index, line ->
            var x = 0
            line.forEach {
                it.placeRelative(x, y + (heights[index] - it.height) / 2)
                x += it.width + gap
            }
            y += heights[index]
        }
        last?.placeRelative(constraints.maxWidth - last.width, (heights[0] - last.height) / 2)
    }
}

private class DetailItem(
    val measurable: Measurable,
    minShrunk: Int,
) {
    val width = measurable.maxIntrinsicWidth(Constraints.Infinity)
    val minWidth = if (measurable.parentData == Shrinkable) minOf(width, minShrunk) else width
}

private fun List<DetailItem>.intoLines(
    width: Int,
    gap: Int,
): List<List<DetailItem>> {
    val lines = mutableListOf<MutableList<DetailItem>>()
    for (item in this) {
        val line = lines.lastOrNull()
        val fits = line != null && line.sumOf { it.minWidth + gap } + item.minWidth <= width
        if (fits) line.add(item) else lines += mutableListOf(item)
    }
    return lines
}

/** 合わせて [total] に収まる幅。縮められる項目どうしは、短いものを残して、残りの幅を等しく分け合う */
private fun List<DetailItem>.widthsWithin(total: Int): List<Int> {
    val widths = map { it.width.coerceIn(0, maxOf(total, 0)) }.toMutableList()
    val shrinking = indices.filter { this[it].minWidth < this[it].width }.sortedBy { this[it].width }
    var rest = total - indices.minus(shrinking.toSet()).sumOf { widths[it] }
    shrinking.forEachIndexed { order, index ->
        widths[index] = minOf(widths[index], maxOf(0, rest / (shrinking.size - order)))
        rest -= widths[index]
    }
    return widths
}

private object Details : DetailScope {
    override fun Modifier.shrinkable(): Modifier = then(Shrinkable)
}

private object Shrinkable : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = Shrinkable
}

private val Gap = 9.dp

/** 省いた名前に残す幅。アイコンと、初めの数文字が見える */
private val MinShrunk = 56.dp
