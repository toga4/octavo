package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 下のタブの 1 つ */
class SectionItem<T>(
    val value: T,
    val label: String,
    val glyph: Glyph,
)

/** 画面の下に置く、一覧の切り替え */
@Composable
fun <T> SectionBar(
    sections: List<SectionItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        Row(
            Modifier
                .selectableGroup()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ).fillMaxWidth(),
        ) {
            sections.forEach { section ->
                val isSelected = section.value == selected
                val color = if (isSelected) colors.text else colors.subtle
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .weight(1f)
                            .selectable(isSelected, role = Role.Tab) { onSelect(section.value) }
                            .heightIn(min = 46.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .size(width = 44.dp, height = 28.dp)
                                .background(if (isSelected) colors.raised else Color.Transparent, CircleShape),
                    ) { GlyphIcon(section.glyph, null, size = 17.dp, tint = color, strokeWidth = 2.2f) }
                    Text(section.label, style = OctavoTheme.type.label.copy(fontSize = 13.sp), color = color)
                }
            }
        }
    }
}
