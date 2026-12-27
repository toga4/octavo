package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text

/** 一覧の行の代わりに見せる文 */
@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.body,
    color = OctavoTheme.colors.subtle,
    modifier = modifier.padding(horizontal = ScreenEdge, vertical = 14.dp),
)
