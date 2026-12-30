package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.CENTER_HEIGHT
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

@Composable
internal fun Items(
    list: MarkdownBlock.Items,
    style: TextStyle,
    actions: MarkdownActions,
) {
    val spacing = if (list.isLoose) 7.dp else 0.dp
    val markWidth = markWidth(list.items, style)
    val lead = LocalBodyLead.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        list.items.forEachIndexed { index, item ->
            val marker = item.marker
            val separator = if (index == 0) lead.separator else spacing.toBreak()
            Lead(BodyLead(separator, lead.indent + marker.toText(), lead.indent + marker.indent())) {
                if (marker is MarkdownBlock.Marker.Task) {
                    TaskItem(marker, item.content, style, actions, spacing, markWidth)
                } else {
                    Row {
                        Marker(marker, style, markWidth)
                        Blocks(item.content, style, actions, Modifier.weight(1f).alignByBaseline(), spacing)
                    }
                }
            }
        }
    }
}

/**
 * チェックボックスのある項目。
 *
 * 押せる本文では、印だけでなく、項目の文のどこを押しても切り替わる。
 * 文の下に続く子の項目やコードは、この項目の文ではないため、押しても切り替えない。
 */
@Composable
private fun TaskItem(
    task: MarkdownBlock.Marker.Task,
    content: List<MarkdownBlock>,
    style: TextStyle,
    actions: MarkdownActions,
    spacing: Dp,
    markWidth: Dp,
) {
    val state = if (task.isDone) "Done" else "Not done"
    val onToggle = actions.onToggleTask
    val click =
        if (onToggle == null) {
            Modifier.semantics(mergeDescendants = true) { stateDescription = state }
        } else {
            Modifier
                .semantics { stateDescription = state }
                .toggleable(task.isDone, role = Role.Checkbox) { onToggle(task.index) }
        }
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        KeepTapsInLine {
            Row(Modifier.fillMaxWidth().then(click)) {
                Marker(task, style, markWidth)
                Blocks(content.take(1), style, actions, Modifier.weight(1f).alignByBaseline())
            }
        }
        val rest = content.drop(1)
        if (rest.isNotEmpty()) {
            Lead(LocalBodyLead.current.next(spacing.toBreak())) {
                Blocks(rest, style, actions, Modifier.padding(start = markWidth), spacing)
            }
        }
    }
}

/**
 * 行頭の印を置く幅。
 *
 * 点・チェックボックス・1 桁の番号では同じ幅にして、文の始まりをそろえる。
 * 桁の多い番号が 1 つでもあれば、一覧のすべての項目を、その番号に合わせて広げる。
 * ほかの一覧は広げない。すべてを広げると、入れ子が深くなるたびに、文を書く幅が狭くなる。
 */
@Composable
private fun markWidth(
    items: List<MarkdownBlock.Item>,
    style: TextStyle,
): Dp {
    val numbers = items.mapNotNull { (it.marker as? MarkdownBlock.Marker.Number)?.value }
    val digits = numbers.maxOfOrNull { "$it".length } ?: 0
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val density = LocalDensity.current
    val number =
        remember(digits, style, density) {
            // 数字の幅は、どの書体でもほとんど同じである
            val width = measurer.measure("0".repeat(digits) + ".", style, softWrap = false).size.width
            with(density) { width.toDp() } + NumberGap
        }
    return maxOf(style.markSize() + MarkGap, number)
}

/** 行頭の印。[width] の中で、点はチェックボックスと中心をそろえ、番号は文の側に寄せる */
@Composable
private fun RowScope.Marker(
    marker: MarkdownBlock.Marker,
    style: TextStyle,
    width: Dp,
) {
    when (marker) {
        MarkdownBlock.Marker.Bullet -> {
            Bullet(style, width)
        }

        is MarkdownBlock.Marker.Number -> {
            DisableSelection {
                Text(
                    "${marker.value}.",
                    style = style,
                    textAlign = TextAlign.End,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline().width(width).padding(end = NumberGap),
                )
            }
        }

        is MarkdownBlock.Marker.Task -> {
            Box(Modifier.alignBy(centerOnText(style)).width(width)) {
                CheckMark(marker.isDone, size = style.markSize())
            }
        }

        MarkdownBlock.Marker.None -> {
            Spacer(Modifier.width(width))
        }
    }
}

/** 項目の頭の点。書体によって大きさと位置が違うため、文字では書かず、文字の大きさに合わせて描く */
@Composable
private fun RowScope.Bullet(
    style: TextStyle,
    width: Dp,
) {
    val color = OctavoTheme.colors.text
    val size = style.markSize()
    Canvas(Modifier.alignBy(centerOnText(style)).width(width).height(size * BULLET_SIZE)) {
        drawCircle(color, center = Offset(size.toPx() / 2, this.size.height / 2), radius = this.size.height / 2)
    }
}

/** チェックボックスの大きさ。文字と同じ大きさにする */
@Composable
private fun TextStyle.markSize(): Dp = with(LocalDensity.current) { fontSize.toDp() }

/**
 * [content] の中のものを、その行を押したときにだけ動かす。
 *
 * Compose は小さいものの押せる範囲を広げる。
 * そのままでは、リンクの上下の行の文を押すとリンクが開き、項目のすぐ下の文を押すと項目が切り替わる。
 * 指が少しずれても押せるように、わずかに広げた範囲は残す。
 */
@Composable
private fun KeepTapsInLine(content: @Composable () -> Unit) {
    val current = LocalViewConfiguration.current
    val narrowed =
        remember(current) {
            object : ViewConfiguration by current {
                override val minimumTouchTargetSize = DpSize(current.minimumTouchTargetSize.width, LineTapHeight)
            }
        }
    CompositionLocalProvider(LocalViewConfiguration provides narrowed, content = content)
}

/** [style] で書いた、ベースラインでそろえる文字と、中心をそろえるための線の位置 */
@Composable
private fun centerOnText(style: TextStyle): (Measured) -> Int {
    val centerHeight = with(LocalDensity.current) { (style.fontSize * CENTER_HEIGHT).roundToPx() }
    return { it.measuredHeight / 2 + centerHeight }
}

/** 項目の頭の点の直径の、文字の大きさに対する割合 */
private const val BULLET_SIZE = 0.4f

/** 1 行の文を押せる高さ。行の高さに、上下 4 dp ずつを足した大きさである */
private val LineTapHeight = 29.dp

/** チェックボックスと文の間 */
private val MarkGap = 7.dp

/** 番号と文の間。「.」の右には隙間があるため、チェックボックスより狭くする */
private val NumberGap = 5.dp
