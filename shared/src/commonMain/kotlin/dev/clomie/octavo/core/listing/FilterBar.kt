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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.ListBarScope
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.ViewButton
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

/** 何を並べるかを、メニューから選ぶ。[value] は、必ず [choices] のどれかにする。[FilterBar] の左端に置く */
@Composable
fun <T> ViewMenu(
    value: T,
    choices: List<MenuChoice<T>>,
    description: String,
    onChange: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        ViewButton(choices.first { it.value == value }.label, description, onClick = { isOpen = true })
        CurrentMenu(isOpen, value, choices, onClose = { isOpen = false }, onChange)
    }
}

/**
 * 数が決まっている条件を、メニューから選ぶ。null は、絞らないときの値である。
 *
 * 並び順のように、いつも 1 つを選んでいるものは null にできないため、[ViewMenu] か [SortMenu] を使う。
 */
@Composable
fun <T : Any> MenuFilter(
    value: T?,
    choices: List<MenuChoice<T>>,
    name: String,
    onChange: (T?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val label = choices.firstOrNull { it.value == value }?.label ?: name
    Box(modifier) {
        MenuChip(label, "Filter by ${name.lowercase()}", onClick = { isOpen = true }, isChosen = value != null)
        val all = MenuChoice<T?>(null, "All")
        val rest =
            choices.mapIndexed { index, choice ->
                MenuChoice<T?>(choice.value, choice.label, startsGroup = index == 0, icon = choice.icon)
            }
        CurrentMenu(isOpen, value, listOf(all) + rest, onClose = { isOpen = false }, onChange)
    }
}

/**
 * 並べ替えるボタン。絞り込みと見分けられるように、値の代わりに、今の向きのアイコンを見せる。
 *
 * 絞り込みのボタンと一緒に横に送られて隠れないように、[FilterBar] の外に置く。
 */
@Composable
fun <T : OrderBasis> ListBarScope.SortMenu(
    value: Order<T>,
    /** 選べる基準。先頭の基準の降順を初めの順とみなし、別の順に変えると、ボタンを塗る */
    bases: List<T>,
    onChange: (Order<T>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val glyph = if (value.direction == Direction.Descending) Glyph.NewestFirst else Glyph.OldestFirst
    // 今の基準の項目と今の向きの項目は、どちらも value と同じ値になるため、両方に印が付く
    val choices =
        bases.map { MenuChoice(value.copy(basis = it), it.label) } +
            Direction.entries.mapIndexed { index, direction ->
                MenuChoice(
                    value.copy(direction = direction),
                    direction.labelFor(value.basis),
                    startsGroup = index == 0,
                )
            }
    Box(modifier) {
        BarButton(glyph, "Sort", isChosen = value != Order(bases.first()), onClick = { isOpen = true })
        CurrentMenu(isOpen, value, choices, onClose = { isOpen = false }, onChange)
    }
}

/** 言葉で絞る欄を開くボタン */
@Composable
fun ListBarScope.WordsButton(onClick: () -> Unit) =
    BarButton(Glyph.Filter, "Filter by words", isChosen = false, onClick)

/** 一覧の上のバーの右端に並べるボタン。[isChosen] なら、[MenuChip] と同じ色で塗る */
@Composable
internal fun BarButton(
    glyph: Glyph,
    description: String,
    isChosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    GlyphButton(
        glyph,
        description,
        onClick,
        modifier.drawBehind { if (isChosen) drawCircle(colors.raised, radius = 15.dp.toPx()) },
        glyphSize = 17.dp,
        tint = if (isChosen) colors.text else colors.subtle,
    )
}

/** [value] に印を付けた [ChoiceMenu] */
@Composable
private fun <T> CurrentMenu(
    isOpen: Boolean,
    value: T,
    choices: List<MenuChoice<T>>,
    onClose: () -> Unit,
    onChange: (T) -> Unit,
) = ChoiceMenu(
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
    onClose,
    onSelect = onChange,
)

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
