package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
    /** 押すと、元に戻せないことが起きる */
    val isDangerous: Boolean = false,
    val icon: (@Composable () -> Unit)? = null,
)

/** 押したボタンから開き、[choices] から 1 つを選ぶメニュー。ボタンと同じ親の中に置く */
@Composable
fun <T> ChoiceMenu(
    isOpen: Boolean,
    choices: List<MenuChoice<T>>,
    onClose: () -> Unit,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** 文を書いている途中で開く。焦点を取ると、キーボードが閉じる */
    isWriting: Boolean = false,
) {
    if (isOpen && isWriting) {
        // 焦点の無いメニューは「戻る」を受け取れず、代わりに後ろの入力欄が閉じる
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    }
    MenuPanel(isOpen, onClose, modifier, isFocusable = !isWriting) {
        choices.forEach { choice ->
            if (choice.startsGroup) HorizontalDivider(color = OctavoTheme.colors.line)
            MenuRow(
                Modifier.clickable(role = Role.Button) {
                    onClose()
                    onSelect(choice.value)
                },
            ) {
                choice.icon?.invoke()
                Text(
                    choice.label,
                    style = OctavoTheme.type.label,
                    color = if (choice.isDangerous) OctavoTheme.colors.removed else Color.Unspecified,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (choice.isCurrent) {
                    GlyphIcon(Glyph.Check, "Selected", size = 14.dp, strokeWidth = 3f)
                } else if (choice.opensMore) {
                    NextMark()
                }
            }
        }
    }
}
