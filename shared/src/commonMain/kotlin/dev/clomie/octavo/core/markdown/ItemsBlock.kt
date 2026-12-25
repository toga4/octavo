package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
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
            Row {
                Marker(item.marker, style, actions.onToggleTask)
                Blocks(item.content, style, actions, Modifier.weight(1f).alignByBaseline(), spacing)
            }
        }
    }
}

@Composable
private fun RowScope.Marker(
    marker: MarkdownBlock.Marker,
    style: TextStyle,
    onToggleTask: ((Int) -> Unit)?,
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
                TaskMark(marker, style, onToggleTask)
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
 * 押せる本文では、印のまわりの余白も含めて押せるようにする。
 */
@Composable
private fun RowScope.TaskMark(
    task: MarkdownBlock.Marker.Task,
    style: TextStyle,
    onToggle: ((Int) -> Unit)?,
) {
    val state = Modifier.semantics { stateDescription = if (task.isDone) "済み" else "まだ" }
    val click =
        if (onToggle == null) {
            state
        } else {
            state.toggleable(task.isDone, role = Role.Checkbox) { onToggle(task.index) }
        }
    val size = with(LocalDensity.current) { style.fontSize.toDp() }
    CheckMark(
        task.isDone,
        centerOnText(style)
            .then(click)
            .padding(top = 2.dp, end = 7.dp, bottom = 2.dp),
        size,
    )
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
