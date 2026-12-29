package dev.clomie.octavo.core.listing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.BoxShape
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.box
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 名前の付いた欄を押すと、検索欄のある一覧を開く */
@Composable
fun PickField(
    value: NameChoice,
    choices: Choices<NameChoice>,
    name: String,
    onFind: (String) -> Unit,
    onPick: (NameChoice) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(name, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
    PickButton(value, choices, name, onFind, onPick)
}

/** [PickField] から、欄の名前を除いたもの。[name] は読み上げに使う */
@Composable
fun PickButton(
    value: NameChoice?,
    choices: Choices<NameChoice>,
    name: String,
    onFind: (String) -> Unit,
    onPick: (NameChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    MeasuredBox(modifier) { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(BoxShape)
                    .clickable(onClickLabel = "Choose $name", role = Role.DropdownList) { isOpen = true }
                    .box(),
        ) {
            Text(
                value?.name.orEmpty(),
                style = OctavoTheme.type.body,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
            MenuMark()
        }
        PickMenu(
            isOpen,
            Pick(
                picked = listOfNotNull(value),
                choices = choices,
                onFind = onFind,
                onPick = {
                    isOpen = false
                    onPick(it)
                },
            ),
            hint = name,
            width,
            onClose = { isOpen = false },
        ) { ChoiceLabel(it.name) }
    }
}
