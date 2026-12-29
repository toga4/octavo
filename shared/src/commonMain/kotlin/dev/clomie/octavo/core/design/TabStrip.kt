package dev.clomie.octavo.core.design

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.visible
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.clomie.octavo.core.text.toShortCount
import kotlin.math.ceil

/**
 * 画面の見出しに並べる、一覧の切り替え。
 *
 * 選んだタブの下線は、[state] のページの動きに合わせて、隣のタブへ動く。
 * 幅に収まらなければ横に送れるようにし、選んだタブが見える所まで送る。
 */
@Composable
fun <T> TabStrip(
    tabs: List<TabItem<T>>,
    state: TabPagerState<T>,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    // 下線を描くために測る、各タブの左端と幅
    val starts = rememberFloats(tabs.size)
    val widths = rememberFloats(tabs.size)
    val scroll = rememberScrollState()
    val target = tabs.indexOfFirst { it.value == state.target }
    // 幅に収まるかどうかは、並べた後に決まる
    LaunchedEffect(target, scroll.maxValue) {
        if (target >= 0) scroll.show(starts[target], widths[target])
    }
    Row(
        modifier
            .horizontalScroll(scroll)
            .selectableGroup()
            .drawBehind {
                val place = state.position.coerceIn(0f, (tabs.size - 1).toFloat())
                val from = place.toInt()
                val to = minOf(from + 1, tabs.size - 1)
                val fraction = place - from
                val thickness = 2.dp.toPx()
                drawRect(
                    colors.text,
                    topLeft = Offset(lerp(starts[from], starts[to], fraction), size.height - thickness),
                    size = Size(lerp(widths[from], widths[to], fraction), thickness),
                )
            },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        tabs.forEachIndexed { index, tab ->
            TabButton(
                tab,
                isSelected = tab.value == state.selected,
                onClick = { state.select(tab.value) },
                modifier =
                    Modifier.onPlaced {
                        starts[index] = it.positionInParent().x
                        widths[index] = it.size.width.toFloat()
                    },
            )
        }
    }
}

/** [start] から [width] の幅が見えるように、足りない分だけ送る */
private suspend fun ScrollState.show(
    start: Float,
    width: Float,
) {
    val end = start + width - viewportSize
    if (start < value) {
        animateScrollTo(start.toInt())
    } else if (end > value) {
        animateScrollTo(ceil(end).toInt())
    }
}

@Composable
private fun rememberFloats(size: Int) =
    remember(size) { mutableStateListOf<Float>().apply { repeat(size) { add(0f) } } }

class TabItem<T>(
    val value: T,
    val label: String,
    /** まだ数えていないときは null */
    val count: Int?,
    /** 数の前に置く、何の数かを表すアイコン */
    val glyph: Glyph? = null,
    /** アイコンと数の色 */
    val countTint: Color = Color.Unspecified,
    /** 数が後から決まる。決まっても右のタブが動かないように、2 桁の幅を初めから空ける */
    val reservesCount: Boolean = false,
)

@Composable
private fun TabButton(
    tab: TabItem<*>,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .height(42.dp)
                .selectable(isSelected, role = Role.Tab, onClick = onClick),
    ) {
        val style = OctavoTheme.type.label.copy(fontSize = 13.sp)
        val count = SpanStyle(tab.countTint.takeOrElse { colors.subtle }, fontWeight = FontWeight.Normal)
        val isCountApart = tab.glyph != null
        val label = { shown: String? ->
            buildAnnotatedString {
                append(tab.label)
                if (shown != null && !isCountApart) withStyle(count) { append(" $shown") }
            }
        }
        Box {
            Text(
                label(tab.count?.toShortCount()),
                style = style,
                color = if (isSelected) colors.text else colors.subtle,
            )
            if (tab.reservesCount) Text(label("00"), Modifier.visible(false), style = style)
        }
        if (tab.glyph != null) GlyphIcon(tab.glyph, null, size = 13.dp, tint = count.color, strokeWidth = 2.4f)
        if (tab.count != null && isCountApart) Text(tab.count.toShortCount(), style = style.merge(count))
    }
}
