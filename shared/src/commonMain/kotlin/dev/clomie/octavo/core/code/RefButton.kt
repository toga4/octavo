package dev.clomie.octavo.core.code

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 選んでいるブランチかタグ。押すと、選び直す一覧を開き、1 つ選ぶと閉じる */
@Composable
fun <T : Choice> RefButton(
    /** 選ぶまでは null */
    name: String?,
    /** 選ぶ前と、検索欄に見せる文 */
    hint: String,
    description: String,
    pick: Pick<T>,
    modifier: Modifier = Modifier,
    label: @Composable RowScope.(T) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val color = if (name == null) OctavoTheme.colors.subtle else OctavoTheme.colors.accent
    Box(modifier) {
        BranchName(
            name ?: hint,
            color,
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = description, role = Role.DropdownList) { isOpen = true }
                .heightIn(min = 30.dp),
        ) { MenuMark(tint = color) }
        PickMenu(
            isOpen,
            Pick(
                pick.picked,
                pick.choices,
                pick.onFind,
                onPick = {
                    isOpen = false
                    pick.onPick(it)
                },
            ),
            hint = hint,
            width = 288.dp,
            onClose = { isOpen = false },
            item = label,
        )
    }
}
