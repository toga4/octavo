package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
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
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        list.items.forEach { item ->
            val marker = item.marker
            if (marker is MarkdownBlock.Marker.Task) {
                TaskItem(marker, item.content, style, actions, spacing)
            } else {
                Row {
                    Marker(marker, style)
                    Blocks(item.content, style, actions, Modifier.weight(1f).alignByBaseline(), spacing)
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
                Marker(task, style)
                Blocks(content.take(1), style, actions, Modifier.weight(1f).alignByBaseline())
            }
        }
        val rest = content.drop(1)
        if (rest.isNotEmpty()) {
            Blocks(rest, style, actions, Modifier.padding(start = style.taskMarkSize() + TaskMarkGap), spacing)
        }
    }
}

@Composable
private fun RowScope.Marker(
    marker: MarkdownBlock.Marker,
    style: TextStyle,
) {
    val text =
        when (marker) {
            MarkdownBlock.Marker.Bullet -> {
                Bullet(style)
                return
            }

            is MarkdownBlock.Marker.Number -> {
                "${marker.value}."
            }

            MarkdownBlock.Marker.None -> {
                ""
            }

            is MarkdownBlock.Marker.Task -> {
                TaskMark(marker, style)
                return
            }
        }
    Text(
        text,
        style = style,
        textAlign = TextAlign.End,
        modifier = Modifier.alignByBaseline().widthIn(min = MarkerWidth).padding(end = 5.dp),
    )
}

/** 項目の頭の点。書体によって大きさと位置が違うため、文字では書かず、文字の大きさに合わせて描く */
@Composable
private fun RowScope.Bullet(style: TextStyle) {
    val color = OctavoTheme.colors.text
    val size = with(LocalDensity.current) { (style.fontSize * BULLET_SIZE).toDp() }
    Canvas(
        centerOnText(style)
            .width(MarkerWidth)
            .padding(end = 7.dp)
            .height(size),
    ) { drawCircle(color, center = Offset(this.size.width - this.size.height / 2, this.size.height / 2)) }
}

/**
 * 文字と同じ大きさのチェックボックス。最初の行の文字と、中心をそろえる。
 *
 * 行の高さの中での文字の位置は書体によって違うため、行ではなくベースラインを基準にする。
 */
@Composable
private fun RowScope.TaskMark(
    task: MarkdownBlock.Marker.Task,
    style: TextStyle,
) = CheckMark(task.isDone, centerOnText(style).padding(end = TaskMarkGap), style.taskMarkSize())

@Composable
private fun TextStyle.taskMarkSize(): Dp = with(LocalDensity.current) { fontSize.toDp() }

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

/** [style] で書いた、ベースラインでそろえる文字と、中心をそろえる */
@Composable
private fun RowScope.centerOnText(style: TextStyle): Modifier {
    val centerHeight = with(LocalDensity.current) { (style.fontSize * CENTER_HEIGHT).roundToPx() }
    return Modifier.alignBy { it.measuredHeight / 2 + centerHeight }
}

/** 項目の頭の点の直径の、文字の大きさに対する割合 */
private const val BULLET_SIZE = 0.4f
private val MarkerWidth = 17.dp

/** 1 行の文を押せる高さ。行の高さに、上下 4 dp ずつを足した大きさである */
private val LineTapHeight = 29.dp

/** チェックボックスと文の間 */
private val TaskMarkGap = 7.dp
