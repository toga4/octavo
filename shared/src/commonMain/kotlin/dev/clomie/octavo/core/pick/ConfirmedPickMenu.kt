package dev.clomie.octavo.core.pick

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph

/** [ConfirmedPickMenu] で、選んだ後に見せるもの */
class PickConfirmation<T>(
    val glyph: Glyph,
    /** 押すと何が起きるか */
    val message: (T) -> String,
    /** 押すボタンの文 */
    val label: (T) -> String,
    /** 別の変更を送っている間は、false にする */
    val enabled: Boolean,
)

/** 選ぶ一覧。選んでもすぐには変えず、同じ場所で、もう一度押してから [onConfirm] を呼ぶ */
@Composable
fun <T : Choice> ConfirmedPickMenu(
    isOpen: Boolean,
    /** 今の値。選んでも何も起きない */
    current: T?,
    choices: Choices<T>,
    onFind: (word: String) -> Unit,
    hint: String,
    confirmation: PickConfirmation<T>,
    onClose: () -> Unit,
    onConfirm: (T) -> Unit,
    modifier: Modifier = Modifier,
    item: @Composable RowScope.(T) -> Unit,
) {
    var chosen by remember { mutableStateOf<T?>(null) }
    PickMenu(
        isOpen && chosen == null,
        Pick(
            picked = listOfNotNull(current),
            choices = choices,
            onFind = onFind,
            onPick = { if (it.key == current?.key) onClose() else chosen = it },
        ),
        hint,
        width = 288.dp,
        onClose,
        modifier,
        item,
    )
    chosen?.let { choice ->
        ConfirmMenu(
            isOpen,
            confirmation.message(choice),
            confirmation.label(choice),
            confirmation.glyph,
            onClose = {
                chosen = null
                onClose()
            },
            onConfirm = { onConfirm(choice) },
            modifier,
            enabled = confirmation.enabled,
        )
    }
}
