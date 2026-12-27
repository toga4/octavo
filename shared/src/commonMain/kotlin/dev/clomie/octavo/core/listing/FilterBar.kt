package dev.clomie.octavo.core.listing

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.ListBarScope
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 一覧を絞る条件を選ぶボタンを、バーの空いている幅に並べる。収まらないときは、横に送れる */
@Composable
fun ListBarScope.FilterBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    modifier =
        modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ScreenEdge),
    content = content,
)

/** 選ぶ一覧の項目の名前 */
@Composable
fun RowScope.ChoiceLabel(
    name: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) = Text(
    name,
    color = color,
    style = OctavoTheme.type.label,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier.weight(1f),
)

/** 数が決まっている条件を、メニューから選ぶ。[default] は、絞らないときの値である */
@Composable
fun <T> MenuFilter(
    value: T,
    default: T,
    choices: List<MenuChoice<T>>,
    name: String,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** [default] のときに見せる文 */
    defaultLabel: String = name,
    description: String = "Filter by ${name.lowercase()}",
) {
    var isOpen by remember { mutableStateOf(false) }
    val chosen = choices.firstOrNull { it.value == value }
    val label = if (value == default) defaultLabel else chosen?.label ?: name
    Box(modifier) {
        MenuChip(label, description, onClick = { isOpen = true }, isChosen = value != default)
        ChoiceMenu(
            isOpen,
            choices.map { choice ->
                MenuChoice(
                    choice.value,
                    choice.label,
                    isCurrent = choice.value == value,
                    startsGroup = choice.startsGroup,
                    icon = choice.icon,
                )
            },
            onClose = { isOpen = false },
            onSelect = onChange,
        )
    }
}

/** リポジトリによって数が増える条件を、検索欄のある一覧から選ぶ。選んでいるものをもう一度押すと、絞るのをやめる */
@Composable
fun <T : Choice> PickFilter(
    value: T?,
    choices: Choices<T>,
    name: String,
    label: (T) -> String,
    onFind: (String) -> Unit,
    onChange: (T?) -> Unit,
    modifier: Modifier = Modifier,
    item: @Composable RowScope.(T) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        MenuChip(
            value?.let(label) ?: name,
            "Filter by ${name.lowercase()}",
            onClick = { isOpen = true },
            isChosen = value != null,
        )
        PickMenu(
            isOpen,
            Pick(
                picked = listOfNotNull(value),
                choices = choices,
                onFind = onFind,
                // 1 つだけを選ぶため、選んだら閉じる
                onPick = { picked ->
                    isOpen = false
                    onChange(picked.takeIf { it.key != value?.key })
                },
            ),
            hint = "Find by name",
            width = 268.dp,
            onClose = { isOpen = false },
            item = item,
        )
    }
}
