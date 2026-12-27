package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** [MoreMenu] の 1 行 */
class MoreItem private constructor(
    val label: String,
    val glyph: Glyph,
    val isDangerous: Boolean,
    internal val onSelect: () -> Unit,
    /** 押すと、同じ場所に続けて開くもの。null なら、すぐに [onSelect] を呼ぶ */
    internal val panel: MorePanel?,
) {
    constructor(label: String, glyph: Glyph, onSelect: () -> Unit) : this(label, glyph, false, onSelect, panel = null)

    constructor(label: String, glyph: Glyph, isDangerous: Boolean = false, panel: MorePanel) :
        this(label, glyph, isDangerous, onSelect = {}, panel)
}

/** [MoreMenu] から続けて開く、メニューか一覧 */
typealias MorePanel = @Composable (isOpen: Boolean, onClose: () -> Unit) -> Unit

/** 画面の右上の「More」。めったに使わない操作を置く。[items] が空なら、ボタンも見せない */
@Composable
fun MoreMenu(
    items: List<MoreItem>,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    var isOpen by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    Box(modifier) {
        GlyphButton(Glyph.More, "More", onClick = { isOpen = true }, strokeWidth = 3f)
        ChoiceMenu(
            isOpen,
            items.mapIndexed { index, item ->
                MenuChoice(
                    item,
                    item.label,
                    startsGroup = item.isDangerous && index > 0 && !items[index - 1].isDangerous,
                    opensMore = item.panel != null,
                    isDangerous = item.isDangerous,
                ) { GlyphIcon(item.glyph, null, tint = item.color) }
            },
            onClose = { isOpen = false },
            onSelect = { if (it.panel == null) it.onSelect() else opened = it.label },
        )
        items.forEach { item -> item.panel?.invoke(opened == item.label) { opened = null } }
    }
}

private val MoreItem.color: Color
    @Composable get() = if (isDangerous) OctavoTheme.colors.removed else OctavoTheme.colors.text

/**
 * 元に戻せないことや、ほかの場所を変えることを、もう一度押して確かめるメニュー。押したボタンと同じ親の中に置く。
 *
 * [message] には、[label] を押すと何が起きるかを書く。
 */
@Composable
fun ConfirmMenu(
    isOpen: Boolean,
    message: String,
    label: String,
    glyph: Glyph,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    isDangerous: Boolean = false,
    /** 別の変更を送っている間は、false にする */
    enabled: Boolean = true,
) = MenuPanel(isOpen, onClose, modifier) {
    val colors = OctavoTheme.colors
    val color =
        when {
            !enabled -> colors.faint
            isDangerous -> colors.removed
            else -> colors.text
        }
    Text(
        message,
        style = OctavoTheme.type.body,
        color = colors.subtle,
        modifier = Modifier.width(ConfirmWidth).padding(horizontal = 12.dp, vertical = 8.dp),
    )
    HorizontalDivider(color = colors.line)
    MenuRow(
        Modifier.clickable(enabled, role = Role.Button) {
            onClose()
            onConfirm()
        },
    ) {
        GlyphIcon(glyph, null, tint = color)
        Text(
            label,
            style = OctavoTheme.type.label,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val ConfirmWidth = 264.dp
