package dev.clomie.octavo.core.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.GlyphButton

/** [draft] に書式を付けるボタンの列。キーボードのすぐ上に置く。[button] は、列を横に送っても動かない右端に置く */
@Composable
fun FormatBar(
    draft: TextFieldState,
    modifier: Modifier = Modifier,
    button: @Composable () -> Unit,
) {
    Row(modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            MarkdownFormat.entries.forEach { format ->
                GlyphButton(
                    format.glyph,
                    format.label,
                    onClick = { draft.change(format::applyTo) },
                    // 焦点を取ると、書いている途中でキーボードが閉じる
                    modifier = Modifier.focusProperties { canFocus = false },
                    size = 38.dp,
                )
            }
        }
        button()
    }
}
