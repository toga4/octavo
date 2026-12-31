package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/** 題名を大きく見せない画面の [TopBar]。[name] は画面か人の名前、[note] には、どの PR かや件数などの補足を [NoteText] で置く */
@Composable
fun NamedBar(
    name: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    note: @Composable RowScope.() -> Unit = {},
    buttons: @Composable RowScope.() -> Unit = {},
) = TopBar(onBack, modifier, buttons) {
    Text(
        name,
        style = OctavoTheme.type.heading,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
    )
    note()
}

@Composable
fun NoteText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(text, modifier, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle, maxLines = 1)
