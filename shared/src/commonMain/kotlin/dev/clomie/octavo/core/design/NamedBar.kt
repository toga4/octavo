package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 画面の上に置く、戻るボタンと、画面の名前。[note] は、どの PR かや件数などの補足 */
@Composable
fun NamedBar(
    name: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    note: String = "",
    end: @Composable RowScope.() -> Unit = {},
) = Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
    Text(name, style = OctavoTheme.type.heading)
    Text(
        note,
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(start = 6.dp).weight(1f),
    )
    end()
}
