package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * 今の値を見せ、押すとほかの値を選ぶメニューを開くボタン。[description] は、何を選ぶかを伝える。
 *
 * 値を選んでいないときは、[isChosen] を false にし、[label] に何を選ぶかを書く。
 */
@Composable
fun MenuChip(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isChosen: Boolean = true,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(CircleShape)
                .then(
                    if (isChosen) {
                        Modifier.background(colors.raised)
                    } else {
                        Modifier.border(1.dp, colors.line, CircleShape)
                    },
                ).clickable(onClickLabel = description, role = Role.DropdownList, onClick = onClick)
                .heightIn(min = 30.dp)
                .padding(horizontal = 10.dp),
    ) {
        Text(
            label,
            style = OctavoTheme.type.label,
            color = if (isChosen) colors.text else colors.subtle,
            maxLines = 1,
        )
        GlyphIcon(Glyph.Down, null, size = 11.dp, strokeWidth = 3f)
    }
}
