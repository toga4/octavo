package dev.clomie.octavo.core.pick

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme

/** 選ぶ一覧の 1 項目の、今の状態 */
enum class PickState {
    None,
    Picked,

    /** 押すと、もう一度頼む */
    Again,
}

/** レビュアーやラベルを選ぶ一覧の内容 */
class Pick<T : Choice>(
    /** 今、選んでいるもの */
    val picked: List<T>,
    val choices: Choices<T>,
    /** 開いたときと、検索欄の文が変わったときに呼ぶ */
    val onFind: (word: String) -> Unit,
    /** 押したとき。すぐに変え、続けて選べるように、一覧は開いたままにする */
    val onPick: (T) -> Unit,
    val stateOf: (T) -> PickState = { item ->
        if (picked.any { it.key == item.key }) PickState.Picked else PickState.None
    },
)

/**
 * 選ぶ一覧を開ける行。[content] は、受け取ったボタンを行の中に置く。
 *
 * ボタンを押すと、行の下に、行と同じ幅の一覧を開き、項目を [item] で描く。
 * 選べないときは [pick] が null で、ボタンは何も描かない。
 * [label] はボタンの説明、[hint] は検索欄に薄く見せる文である。
 */
@Composable
fun <T : Choice> PickLine(
    pick: Pick<T>?,
    label: String,
    hint: String,
    item: @Composable RowScope.(T) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (button: @Composable () -> Unit) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    MeasuredBox(modifier) { width ->
        content {
            if (pick != null) {
                GlyphButton(Glyph.Add, label, onClick = { isOpen = true }, size = 34.dp, glyphSize = 14.dp)
            }
        }
        if (pick != null) PickMenu(isOpen, pick, hint, width, onClose = { isOpen = false }, item)
    }
}

/** 自分の幅を [content] に渡す。[PickMenu] を、開くボタンのある行と同じ幅にするために使う */
@Composable
fun MeasuredBox(
    modifier: Modifier = Modifier,
    content: @Composable (width: Dp) -> Unit,
) {
    var width by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    Box(modifier.onSizeChanged { width = with(density) { it.width.toDp() } }) { content(width) }
}

/** 押したボタンから開く、[width] の幅の一覧。ボタンと同じ親の中に置く。[hint] は検索欄に薄く見せる文である */
@Composable
fun <T : Choice> PickMenu(
    isOpen: Boolean,
    pick: Pick<T>,
    hint: String,
    width: Dp,
    onClose: () -> Unit,
    item: @Composable RowScope.(T) -> Unit,
) {
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onClose,
        shape = RoundedCornerShape(12.dp),
        containerColor = OctavoTheme.colors.raised,
    ) { PickList(pick, hint, item, Modifier.width(width)) }
}

@Composable
private fun <T : Choice> PickList(
    pick: Pick<T>,
    hint: String,
    item: @Composable RowScope.(T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val search = rememberTextFieldState()
    val word = search.text.toString().trim()
    LaunchedEffect(word) { pick.onFind(word) }
    // 開いている間は並べ替えず、開いたときに選んでいたものを上に置く
    val first = remember { pick.picked }
    val firstKeys = first.map { it.key }.toSet()
    val choices = pick.choices
    val known = choices.items.associateBy { it.key }
    val top = first.map { known[it.key] ?: it }.filter { it.matches(word) }
    // 別の言葉で探して選んだものは、今の候補に無い
    val rest =
        (choices.items + pick.picked)
            .distinctBy { it.key }
            .filter { it.key !in firstKeys && it.matches(word) }
    Column(modifier) {
        SearchField(search, hint)
        HorizontalDivider(color = OctavoTheme.colors.line)
        Column(Modifier.heightIn(max = ListHeight).verticalScroll(rememberScrollState())) {
            (top + rest).forEachIndexed { index, choice ->
                key(choice.key) {
                    if (index > 0 && index == top.size) HorizontalDivider(color = OctavoTheme.colors.line)
                    PickRow(pick.stateOf(choice), onClick = { pick.onPick(choice) }) { item(choice) }
                }
            }
            choices.error?.let { ErrorRow(it, onRetry = { pick.onFind(word) }) }
            if (choices.isSearching && rest.isEmpty()) {
                Notice("読み込み中")
            } else if (choices.error == null && top.isEmpty() && rest.isEmpty()) {
                Notice("候補が無い")
            }
        }
    }
}

@Composable
private fun SearchField(
    state: TextFieldState,
    hint: String,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(horizontal = 12.dp),
    ) {
        GlyphIcon(Glyph.Search, null, size = 15.dp, tint = colors.subtle)
        BasicTextField(
            state = state,
            textStyle = OctavoTheme.type.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.mark),
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier.weight(1f).semantics { contentDescription = hint },
            decorator = { field ->
                Box {
                    if (state.text.isEmpty()) Text(hint, style = OctavoTheme.type.body, color = colors.subtle)
                    field()
                }
            },
        )
    }
}

@Composable
private fun PickRow(
    state: PickState,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val press =
        if (state == PickState.Again) {
            Modifier.clickable(onClickLabel = "もう一度頼む", role = Role.Button, onClick = onClick)
        } else {
            Modifier.toggleable(state == PickState.Picked, role = Role.Checkbox) { onClick() }
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .then(press)
                .heightIn(min = RowHeight)
                .padding(horizontal = 12.dp),
    ) {
        content()
        when (state) {
            PickState.None -> {}

            PickState.Picked -> {
                GlyphIcon(Glyph.Check, null, size = 14.dp, strokeWidth = 3f)
            }

            PickState.Again -> {
                GlyphIcon(Glyph.Reload, null, size = 15.dp, tint = OctavoTheme.colors.subtle)
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    Text(
        text,
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
    )
}

private val RowHeight = 40.dp

/** キーボードを出しても、一覧の下まで見える高さ。続きがあることが分かるように、最後の行を途中で切る */
private val ListHeight = RowHeight * 7.5f
