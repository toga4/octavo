package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 最初の画面の、どのタブからでもできる操作 */
class HomeActions(
    val onSearch: () -> Unit,
    val onOpenSettings: () -> Unit,
)

/** 最初の画面の、上のバーの右端に置くボタン */
@Composable
fun HomeButtons(
    actions: HomeActions,
    modifier: Modifier = Modifier,
) = Row(modifier) {
    GlyphButton(Glyph.Search, "Search GitHub", actions.onSearch)
    GlyphButton(Glyph.Settings, "Settings", actions.onOpenSettings)
}
