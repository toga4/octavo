package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** PR か Issue の状態の見せ方 */
class StateLook(
    val label: String,
    val glyph: Glyph,
    /** 画面の背景の上に、アイコンを描く色 */
    val color: Color,
)

/** 状態を変えるメニューの 1 項目 */
class StateChoice<T>(
    val value: T,
    val look: StateLook,
    /** 今の状態 */
    val isCurrent: Boolean = false,
    /** 前の項目との間を、線で区切る */
    val startsGroup: Boolean = false,
)

/** 今の状態。押すと、変えられる先の [choices] を選べる */
@Composable
fun <T> StateBadge(
    look: StateLook,
    background: Color,
    contentColor: Color,
    choices: List<StateChoice<T>>,
    isChanging: Boolean,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(background)
                    .clickable(
                        enabled = choices.isNotEmpty() && !isChanging,
                        onClickLabel = "状態を変える",
                        role = Role.DropdownList,
                    ) { isOpen = true }
                    .heightIn(min = 30.dp)
                    .padding(start = 10.dp, end = if (choices.isEmpty()) 12.dp else 8.dp),
        ) {
            GlyphIcon(look.glyph, null, size = 14.dp, tint = contentColor, strokeWidth = 2.4f)
            Text(look.label, style = OctavoTheme.type.label, color = contentColor)
            if (choices.isNotEmpty()) {
                GlyphIcon(
                    if (isChanging) Glyph.Running else Glyph.Down,
                    contentDescription = null,
                    size = 12.dp,
                    tint = contentColor,
                    strokeWidth = 3f,
                )
            }
        }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = OctavoTheme.colors.raised,
        ) {
            choices.forEach { choice ->
                if (choice.startsGroup) HorizontalDivider(color = OctavoTheme.colors.line)
                DropdownMenuItem(
                    // Material の高さでは、Issue の状態を並べたときに画面の半分を覆う
                    modifier = Modifier.height(40.dp),
                    text = { Text(choice.look.label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
                    leadingIcon = { GlyphIcon(choice.look.glyph, null, tint = choice.look.color, strokeWidth = 2.2f) },
                    trailingIcon = {
                        if (choice.isCurrent) GlyphIcon(Glyph.Check, "今の状態", size = 14.dp, strokeWidth = 3f)
                    },
                    onClick = {
                        isOpen = false
                        onChange(choice.value)
                    },
                )
            }
        }
    }
}
