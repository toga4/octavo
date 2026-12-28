package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties

/** 押したボタンから開くメニュー。ボタンと同じ親の中に置き、[MenuRow] を並べる */
@Composable
fun MenuPanel(
    isOpen: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    isFocusable: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = rememberWindowScale()
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = onClose,
        modifier = modifier,
        properties = PopupProperties(focusable = isFocusable),
        shape = remember(scale, shape) { scale.shape(shape) },
        containerColor = OctavoTheme.colors.raised,
    ) { scale.Content { content() } }
}

/** メニューの 1 行。押したときの動きは [modifier] で付ける。右端に印を置くときは、文に `weight(1f)` を付ける */
@Composable
fun MenuRow(
    modifier: Modifier = Modifier,
    /** 前の行の中にあるものを示す字下げ */
    indent: Dp = 0.dp,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .heightIn(min = MenuRowHeight)
            .padding(start = 12.dp + indent, end = 12.dp),
    content = content,
)

/** メニューの中の、書いたものを保存するか、確かめたことを実行するボタン */
@Composable
fun MenuButton(
    label: String,
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 押すと、元に戻せないことが起きる */
    isDangerous: Boolean = false,
) {
    val colors = OctavoTheme.colors
    val color =
        when {
            !enabled -> colors.faint
            isDangerous -> colors.removed
            else -> colors.text
        }
    MenuRow(modifier.clickable(enabled, role = Role.Button, onClick = onClick)) {
        GlyphIcon(glyph, null, tint = color)
        Text(label, style = OctavoTheme.type.label, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Material の高さでは、Issue の状態を並べたときに画面の半分を覆う */
val MenuRowHeight = 40.dp
