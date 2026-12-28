package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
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

/**
 * 画面や、コメントの右上の「More」。めったに使わない操作を置く。[items] が空なら、ボタンも見せない。
 *
 * 同じ画面に 2 つ以上あるときは、読み上げで区別できるように、[name] に何の操作かを書く。
 */
@Composable
fun MoreMenu(
    items: List<MoreItem>,
    modifier: Modifier = Modifier,
    name: String = "More",
    glyphSize: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
) {
    if (items.isEmpty()) return
    var opened by remember { mutableStateOf<String?>(null) }
    MoreMenu(name, modifier, glyphSize, tint) { isOpen, onClose ->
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
            onClose = onClose,
            onSelect = { if (it.panel == null) it.onSelect() else opened = it.label },
        )
        items.forEach { item -> item.panel?.invoke(opened == item.label) { opened = null } }
    }
}

/** 操作の一覧ではないもの ([panel]) を開く「More」 */
@Composable
fun MoreMenu(
    name: String,
    modifier: Modifier = Modifier,
    glyphSize: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    panel: MorePanel,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(
            Glyph.More,
            name,
            onClick = { isOpen = true },
            glyphSize = glyphSize,
            tint = tint,
            strokeWidth = 3f,
        )
        panel(isOpen) { isOpen = false }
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
    Text(
        message,
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.width(ConfirmWidth).padding(horizontal = 12.dp, vertical = 8.dp),
    )
    HorizontalDivider(color = OctavoTheme.colors.line)
    MenuButton(
        label,
        glyph,
        onClick = {
            onClose()
            onConfirm()
        },
        enabled = enabled,
        isDangerous = isDangerous,
    )
}

private val ConfirmWidth = 264.dp
