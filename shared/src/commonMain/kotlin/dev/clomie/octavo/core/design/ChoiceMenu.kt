package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/** [ChoiceMenu] の 1 項目 */
class MenuChoice<T>(
    val value: T,
    val label: String,
    /** 今の値 */
    val isCurrent: Boolean = false,
    /** 前の項目との間を、線で区切る */
    val startsGroup: Boolean = false,
    /** 押すと、続けて選ぶものがある */
    val opensMore: Boolean = false,
    val icon: (@Composable () -> Unit)? = null,
)

/** 押したボタンから開き、[choices] から 1 つを選ぶメニュー。ボタンと同じ親の中に置く */
@Composable
fun <T> ChoiceMenu(
    isOpen: Boolean,
    choices: List<MenuChoice<T>>,
    onClose: () -> Unit,
    onSelect: (T) -> Unit,
    /** 文を書いている途中で開く。焦点を取ると、キーボードが閉じる */
    isWriting: Boolean = false,
) {
    if (isOpen && isWriting) {
        // 焦点の無いメニューは「戻る」を受け取れず、代わりに後ろの入力欄が閉じる
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    }
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = !isWriting),
        shape = RoundedCornerShape(12.dp),
        containerColor = OctavoTheme.colors.raised,
    ) {
        choices.forEach { choice ->
            if (choice.startsGroup) HorizontalDivider(color = OctavoTheme.colors.line)
            DropdownMenuItem(
                // Material の高さでは、Issue の状態を並べたときに画面の半分を覆う
                modifier = Modifier.height(40.dp),
                text = { Text(choice.label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
                leadingIcon = choice.icon,
                trailingIcon = {
                    if (choice.isCurrent) {
                        GlyphIcon(Glyph.Check, "今の値", size = 14.dp, strokeWidth = 3f)
                    } else if (choice.opensMore) {
                        GlyphIcon(Glyph.Next, null, size = 13.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.6f)
                    }
                },
                onClick = {
                    onClose()
                    onSelect(choice.value)
                },
            )
        }
    }
}
