package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
                Blocks(item.content, style, actions, Modifier.weight(1f), spacing)
            }
        }
    }
}

@Composable
private fun Marker(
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
                TaskMark(marker, onToggleTask)
                return
            }
        }
    Text(text, style = style, modifier = Modifier.widthIn(min = 17.dp).padding(end = 5.dp))
}

/** 押せる本文では、印のまわりの余白も含めて押せるようにする */
@Composable
private fun TaskMark(
    task: MarkdownBlock.Marker.Task,
    onToggle: ((Int) -> Unit)?,
) {
    val state = Modifier.semantics { stateDescription = if (task.isDone) "済み" else "まだ" }
    val click =
        if (onToggle == null) {
            state
        } else {
            state.toggleable(task.isDone, role = Role.Checkbox) { onToggle(task.index) }
        }
    CheckMark(task.isDone, click.padding(top = 2.dp, end = 8.dp, bottom = 2.dp))
}
