package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 何を見ているかを示し、押すと別のものを選ぶメニューを開く見出し。[description] は、何を選ぶかを伝える。
 *
 * いつも 1 つを選んでいるため、絞っているかを枠と塗りで示す [MenuChip] と、見た目を分ける。
 */
@Composable
fun ViewButton(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        modifier
            .clickable(onClickLabel = description, role = Role.DropdownList, onClick = onClick)
            .heightIn(min = 30.dp)
            .padding(end = 5.dp),
) {
    Text(label, style = OctavoTheme.type.label.copy(fontSize = 13.sp), color = OctavoTheme.colors.text, maxLines = 1)
    MenuMark(tint = OctavoTheme.colors.subtle)
}
