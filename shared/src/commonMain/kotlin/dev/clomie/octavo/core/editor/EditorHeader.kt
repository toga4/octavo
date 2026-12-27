package dev.clomie.octavo.core.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/**
 * 文を書く欄の上の端。何について書いているかを [glyph] と [title] で見せ、引くと欄の高さが変わる。
 *
 * [action] は、欄に文字を入れるボタンである。無いときだけ、引ける所を示すつまみを出す。
 */
@Composable
fun EditorHeader(
    title: String,
    size: EditorSize,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    action: (@Composable () -> Unit)? = null,
) = EditorHeader(size, onClose, modifier, hasHandle = action == null) {
    if (glyph != null) {
        GlyphIcon(glyph, null, Modifier.padding(end = 6.dp), size = 15.dp, tint = OctavoTheme.colors.subtle)
    }
    Text(
        title,
        style = OctavoTheme.type.label,
        maxLines = 1,
        overflow = TextOverflow.MiddleEllipsis,
        modifier = Modifier.weight(1f, fill = action == null).padding(end = 8.dp),
    )
    if (action != null) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { action() }
    }
}

/** 文を書く欄の上の端。左に [content] を、右に欄を広げるボタンと閉じるボタンを置く */
@Composable
fun EditorHeader(
    size: EditorSize,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    closeLabel: String = "Cancel",
    hasHandle: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val subtle = OctavoTheme.colors.subtle
    val drag = rememberDraggableState { size.drag(-it) }
    Box(modifier.fillMaxWidth().draggable(drag, Orientation.Vertical, onDragStopped = { size.release() })) {
        if (hasHandle) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .size(width = 34.dp, height = 4.dp)
                    .background(subtle.copy(alpha = 0.6f), CircleShape),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            content()
            // 焦点を取ると、書いている途中でキーボードが閉じる
            GlyphButton(
                if (size.isExpanded) Glyph.Shrink else Glyph.Expand,
                if (size.isExpanded) "Collapse editor" else "Expand editor",
                onClick = size::toggle,
                Modifier.focusProperties { canFocus = false },
                size = HEIGHT,
                glyphSize = 16.dp,
                tint = subtle,
            )
            GlyphButton(Glyph.Close, closeLabel, onClose, size = HEIGHT, glyphSize = 17.dp, tint = subtle)
        }
    }
}

private val HEIGHT = 38.dp
