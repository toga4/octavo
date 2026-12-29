package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** アイコンだけのボタン */
@Composable
fun GlyphButton(
    glyph: Glyph,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    glyphSize: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    strokeWidth: Float = 2f,
    isFilled: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier.size(size).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick),
    ) {
        GlyphIcon(
            glyph,
            contentDescription,
            size = glyphSize,
            tint = if (enabled) tint else OctavoTheme.colors.line,
            strokeWidth = strokeWidth,
            isFilled = isFilled,
        )
    }
}

/** 画面の下に置く、色で塗ったボタン */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = OctavoTheme.colors.text,
    contentColor: Color = OctavoTheme.colors.background,
    minHeight: Dp = 42.dp,
    contentPadding: Dp = PillPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(CircleShape)
                .background(if (enabled) color else colors.surface)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = minHeight)
                .padding(horizontal = contentPadding),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) contentColor else colors.subtle) {
            ProvideTextStyle(OctavoTheme.type.label.copy(fontSize = 13.5.sp)) { content() }
        }
    }
}

/** [PillButton] の左右の余白 */
val PillPadding = 18.dp

/** [PillButton] の隣に置く、線で囲んだボタン */
@Composable
fun OutlinedPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 42.dp,
    contentPadding: Dp = PillPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = OctavoTheme.colors
    PillButton(
        onClick = onClick,
        modifier = modifier.border(1.5.dp, if (enabled) colors.subtle else colors.line, CircleShape),
        enabled = enabled,
        color = Color.Transparent,
        contentColor = colors.text,
        minHeight = minHeight,
        contentPadding = contentPadding,
        content = content,
    )
}

/** [SegmentedChoice] の選択肢 */
class Segment<T>(
    val value: T,
    val label: String,
    val glyph: Glyph? = null,
    /** 選んでいるときの、アイコンの色 */
    val tint: Color = Color.Unspecified,
    val enabled: Boolean = true,
)

/** 数が決まっている選択肢を、つなげて並べ、1 つを選ぶ。[isWide] なら、横いっぱいに並べ、余った幅を同じだけ分ける */
@Composable
fun <T> SegmentedChoice(
    options: List<Segment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
) {
    val colors = OctavoTheme.colors
    SegmentRow(
        isWide,
        modifier
            .background(colors.surface, CircleShape)
            .padding(2.dp)
            .selectableGroup(),
    ) {
        options.forEach { option ->
            val isOn = option.value == selected
            val color =
                when {
                    !option.enabled -> colors.line
                    isOn -> colors.text
                    else -> colors.subtle
                }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(if (isOn) colors.line else Color.Transparent)
                        .selectable(isOn, option.enabled, Role.RadioButton) { onSelect(option.value) }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = if (isWide) 4.dp else 14.dp),
            ) {
                option.glyph?.let {
                    val tint = if (isOn) option.tint.takeOrElse { color } else color
                    GlyphIcon(it, null, size = 14.dp, tint = tint, strokeWidth = 2.6f)
                }
                Text(
                    option.label,
                    style = OctavoTheme.type.label,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 選択肢を横に並べる。[isWide] なら、それぞれの中身の幅に、余った幅を同じだけ足す。足りなければ、広いものから縮める */
@Composable
private fun SegmentRow(
    isWide: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { segments, constraints ->
    val widths = segments.map { it.maxIntrinsicWidth(Constraints.Infinity) }.shrinkTo(constraints.maxWidth)
    val spare = if (isWide) constraints.maxWidth - widths.sum() else 0
    // 割り切れない分を、前から 1 px ずつ配る
    val shown =
        segments.mapIndexed { index, segment ->
            val share = spare * (index + 1) / segments.size - spare * index / segments.size
            segment.measure(Constraints.fixedWidth(widths[index] + share))
        }
    layout(shown.sumOf { it.width }, shown.maxOf { it.height }) {
        var x = 0
        shown.forEach {
            it.placeRelative(x, 0)
            x += it.width
        }
    }
}

/** 合わせて [space] に収まるように、広いものだけを同じ幅まで縮める。長い名前の隣で、短い名前が読めなくなるのを防ぐ */
private fun List<Int>.shrinkTo(space: Int): List<Int> {
    var rest = space
    sorted().forEachIndexed { index, width ->
        val share = rest / (size - index)
        if (width > share) return map { minOf(it, share) }
        rest -= width
    }
    return this
}

/** 数が変わる選択肢を、横に送れる 1 行に並べ、1 つを選ぶ */
@Composable
fun <T> ChoicePills(
    choices: List<T>,
    label: (T) -> String,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    modifier = modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
) { choices.forEach { ChoicePill(label(it), isSelected(it), onSelect = { onSelect(it) }) } }

/** 数が変わる選択肢の 1 つ。離して並べ、`selectableGroup` でまとめて使う */
@Composable
fun ChoicePill(
    label: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(CircleShape)
                .background(if (isSelected) colors.text else Color.Transparent)
                .border(1.dp, if (isSelected) Color.Transparent else colors.subtle, CircleShape)
                .selectable(isSelected, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = 32.dp)
                .padding(horizontal = 13.dp),
    ) {
        Text(label, style = OctavoTheme.type.label, color = if (isSelected) colors.background else colors.text)
    }
}

/**
 * 縦に並べる選択肢の 1 つ。選ぶ前に比べたいことが 1 行に収まらないときに、[content] に並べ、`selectableGroup` でまとめて使う。
 *
 * 選んでいることは、左の丸い印で示す。
 */
@Composable
fun ChoiceLine(
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val color = if (isSelected) OctavoTheme.colors.text else OctavoTheme.colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.selectable(isSelected, role = Role.RadioButton, onClick = onSelect),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(16.dp).border(1.5.dp, color, CircleShape),
        ) { if (isSelected) Box(Modifier.size(8.dp).background(color, CircleShape)) }
        content()
    }
}

/** 入っているか切れているかを示すつまみ。押す処理は、つまみを置く行に付ける */
@Composable
fun SwitchMark(
    isOn: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = if (isOn) Alignment.CenterEnd else Alignment.CenterStart,
        modifier =
            modifier
                .size(width = 34.dp, height = 20.dp)
                .background(if (isOn) colors.added else colors.line, CircleShape)
                .padding(3.dp),
    ) {
        Box(Modifier.size(14.dp).background(if (isOn) colors.background else colors.text, CircleShape))
    }
}

/** 確認済みを示す四角い印 */
@Composable
fun CheckMark(
    checked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp,
    /** 一部だけを選んでいることを、横線で示す */
    isPartial: Boolean = false,
    color: Color = OctavoTheme.colors.subtle,
    tickColor: Color = OctavoTheme.colors.background,
) {
    val corner = size * 0.3f
    val border = 1.5.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .background(color, RoundedCornerShape(corner))
                .padding(border)
                .background(
                    if (checked) color else OctavoTheme.colors.background,
                    RoundedCornerShape(corner - border),
                ),
    ) {
        if (checked) {
            val glyph = if (isPartial) Glyph.Minus else Glyph.Check
            GlyphIcon(glyph, null, size = size * 0.65f, tint = tickColor, strokeWidth = 4f)
        }
    }
}
