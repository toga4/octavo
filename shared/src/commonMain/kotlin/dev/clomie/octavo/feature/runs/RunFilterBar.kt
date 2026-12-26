package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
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
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 絞り込みの条件を選ぶボタンを、横に並べる */
@Composable
internal fun RunFilterBar(
    state: RunsUiState,
    onPerform: (RunsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = state.filter

    fun change(next: RunFilter) = onPerform(RunsAction.Filter(next))
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        PickFilter(
            filter.workflow,
            state.workflows,
            name = "ワークフロー",
            label = { it.name },
            onFind = { onPerform(RunsAction.FindWorkflows(it)) },
            onChange = { change(filter.copy(workflow = it)) },
        ) {
            val subtle = OctavoTheme.colors.subtle
            ChoiceLabel(it.name, if (it.isActive) Color.Unspecified else subtle)
            if (!it.isActive) GlyphIcon(Glyph.SlashedCircle, "止めている", size = 14.dp, tint = subtle)
        }
        MenuFilter(
            filter.state,
            RunState.entries.map { value ->
                val look = value.look(OctavoTheme.colors)
                MenuChoice(value, look.label) { GlyphIcon(look.glyph, null, tint = look.color, strokeWidth = 2.6f) }
            },
            name = "状態",
            onChange = { change(filter.copy(state = it)) },
        )
        PickFilter(
            filter.branch,
            state.branches,
            name = "ブランチ",
            label = { it.name },
            onFind = { onPerform(RunsAction.FindBranches(it)) },
            onChange = { change(filter.copy(branch = it)) },
        ) { ChoiceLabel(it.name) }
        MenuFilter(
            filter.event,
            RunEvent.entries.map { MenuChoice(it, it.label) },
            name = "イベント",
            onChange = { change(filter.copy(event = it)) },
        )
        PickFilter(
            filter.actor,
            state.actors,
            name = "実行した人",
            label = { it.actor.name },
            onFind = { onPerform(RunsAction.FindActors(it)) },
            onChange = { change(filter.copy(actor = it)) },
        ) {
            Avatar(it.actor)
            PersonLabel(it.actor, it.name, Modifier.weight(1f))
        }
    }
}

@Composable
internal fun RowScope.ChoiceLabel(
    name: String,
    color: Color = Color.Unspecified,
) = Text(
    name,
    color = color,
    style = OctavoTheme.type.label,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.weight(1f),
)

/** 数が決まっている条件を、メニューから選ぶ。一番上の項目で、絞るのをやめる */
@Composable
private fun <T : Any> MenuFilter(
    value: T?,
    choices: List<MenuChoice<T>>,
    name: String,
    onChange: (T?) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val chosen = choices.firstOrNull { it.value == value }
    Box {
        MenuChip(chosen?.label ?: name, "${name}で絞る", onClick = { isOpen = true }, isChosen = value != null)
        ChoiceMenu(
            isOpen,
            listOf(MenuChoice<T?>(null, "すべて", isCurrent = value == null)) +
                choices.mapIndexed { index, choice ->
                    MenuChoice<T?>(
                        choice.value,
                        choice.label,
                        isCurrent = choice.value == value,
                        startsGroup = index == 0,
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
private fun <T : Choice> PickFilter(
    value: T?,
    choices: Choices<T>,
    name: String,
    label: (T) -> String,
    onFind: (String) -> Unit,
    onChange: (T?) -> Unit,
    item: @Composable RowScope.(T) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        MenuChip(value?.let(label) ?: name, "${name}で絞る", onClick = { isOpen = true }, isChosen = value != null)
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
            hint = "${name}の名前",
            width = 268.dp,
            onClose = { isOpen = false },
            item,
        )
    }
}
