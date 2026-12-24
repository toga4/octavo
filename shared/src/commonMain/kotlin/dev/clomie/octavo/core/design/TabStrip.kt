package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 画面の見出しに並べる、一覧の切り替え */
@Composable
fun <T> TabStrip(
    tabs: List<TabItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        tabs.forEach { TabButton(it, it.value == selected, onClick = { onSelect(it.value) }) }
    }
}

class TabItem<T>(
    val value: T,
    val label: String,
    /** まだ数えていないときは null */
    val count: Int?,
    val glyph: Glyph? = null,
    val glyphTint: Color = Color.Unspecified,
)

@Composable
private fun TabButton(
    tab: TabItem<*>,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .height(42.dp)
                .selectable(isSelected, role = Role.Tab, onClick = onClick)
                .drawBehind {
                    if (isSelected) {
                        val thickness = 2.dp.toPx()
                        drawRect(
                            colors.text,
                            topLeft = Offset(0f, size.height - thickness),
                            size = Size(size.width, thickness),
                        )
                    }
                },
    ) {
        if (tab.glyph != null) GlyphIcon(tab.glyph, null, size = 14.dp, tint = tab.glyphTint, strokeWidth = 2.4f)
        Text(
            buildAnnotatedString {
                append(tab.label)
                withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) {
                    tab.count?.let { append(" $it") }
                }
            },
            style = OctavoTheme.type.label.copy(fontSize = 13.sp),
            color = if (isSelected) colors.text else colors.subtle,
        )
    }
}
