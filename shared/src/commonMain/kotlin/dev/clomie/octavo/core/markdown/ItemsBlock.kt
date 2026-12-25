package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.CheckMark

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
                "•"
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
    Text(text, style = style, modifier = Modifier.alignByBaseline().widthIn(min = 17.dp).padding(end = 5.dp))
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
    val centerHeight = with(LocalDensity.current) { (style.fontSize * CENTER_HEIGHT).roundToPx() }
    CheckMark(
        task.isDone,
        Modifier
            .alignBy { it.measuredHeight / 2 + centerHeight }
            .then(click)
            .padding(top = 2.dp, end = 7.dp, bottom = 2.dp),
        size,
    )
}

/** 日本語の字の中心の、ベースラインからの高さ。字の大きさに対する割合で、多くの書体が同じ値を使う */
private const val CENTER_HEIGHT = 0.38f
