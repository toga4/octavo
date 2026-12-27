package dev.clomie.octavo.core.label

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 一覧を絞るラベルを選ぶボタン。続けて選べるように、選んでも候補の一覧を開いたままにする */
@Composable
fun LabelFilter(
    labels: List<Label>,
    choices: Choices<Label>,
    onFind: (String) -> Unit,
    onToggle: (Label) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val text =
        when (labels.size) {
            0 -> "Label"
            1 -> labels.single().name
            else -> "${labels.first().name} +${labels.size - 1}"
        }
    Box(modifier) {
        MenuChip(text, "Filter by label", onClick = { isOpen = true }, isChosen = labels.isNotEmpty())
        PickMenu(
            isOpen,
            Pick(picked = labels, choices = choices, onFind = onFind, onPick = onToggle),
            hint = "Find by name",
            width = 268.dp,
            onClose = { isOpen = false },
        ) { LabelChoice(it) }
    }
}
