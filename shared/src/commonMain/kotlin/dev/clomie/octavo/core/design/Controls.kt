package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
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

/** 並べた選択肢から 1 つを選ぶ */
@Composable
fun <T> SegmentedChoice(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = OctavoTheme.colors
    Row(
        modifier =
            modifier
                .background(colors.surface, CircleShape)
                .padding(2.dp)
                .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(if (on) colors.line else Color.Transparent)
                        .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 14.dp),
            ) {
                Text(label, style = OctavoTheme.type.label, color = if (on) colors.text else colors.subtle)
            }
        }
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
