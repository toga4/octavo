package dev.clomie.octavo.core.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.color
import dev.clomie.octavo.core.markdown.glyph

/** [draft] に書式を付けるボタンの列。キーボードのすぐ上に置く。[button] は、列を横に送っても動かない右端に置く */
@Composable
fun FormatBar(
    draft: TextFieldState,
    modifier: Modifier = Modifier,
    button: @Composable () -> Unit,
) {
    Row(modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).padding(end = 6.dp).horizontalScroll(rememberScrollState())) {
            MarkdownFormat.entries.forEach { FormatButton(it, draft) }
        }
        button()
    }
}

@Composable
private fun FormatButton(
    format: MarkdownFormat,
    draft: TextFieldState,
) {
    var isOpen by remember { mutableStateOf(false) }
    val canChange by remember(format, draft) { derivedStateOf { format.canChange(draft.content) } }
    Box {
        GlyphButton(
            format.glyph,
            format.label,
            onClick = { if (format.options.size > 1) isOpen = true else draft.change(format::applyTo) },
            // 焦点を取ると、書いている途中でキーボードが閉じる
            modifier = Modifier.focusProperties { canFocus = false },
            size = 38.dp,
            enabled = canChange,
        )
        if (format.options.size > 1) {
            ChoiceMenu(
                isOpen,
                format.options.map { MenuChoice(it, it.label, icon = it.alert?.let { kind -> { AlertIcon(kind) } }) },
                onClose = { isOpen = false },
                onSelect = { option -> draft.change { format.applyTo(it, option) } },
                isWriting = true,
            )
        }
    }
}

@Composable
private fun AlertIcon(kind: MarkdownBlock.Alert.Kind) =
    GlyphIcon(kind.glyph, null, size = 15.dp, tint = kind.color(OctavoTheme.colors))
