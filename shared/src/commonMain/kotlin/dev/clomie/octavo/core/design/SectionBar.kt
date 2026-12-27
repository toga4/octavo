package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 下のタブの 1 つ */
class SectionItem<T>(
    val value: T,
    /** 読み上げる名前 */
    val label: String,
    val glyph: Glyph,
    /** まだ見ていないものがある */
    val hasNews: Boolean = false,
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .weight(1f)
                            .selectable(isSelected, role = Role.Tab) { onSelect(section.value) }
                            .heightIn(min = 50.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .size(width = 60.dp, height = 34.dp)
                                .background(if (isSelected) colors.raised else Color.Transparent, CircleShape),
                    ) {
                        GlyphIcon(section.glyph, section.label, size = 24.dp, tint = color, strokeWidth = 1.9f)
                        if (section.hasNews) {
                            Box(
                                Modifier
                                    .offset(x = 11.dp, y = (-9).dp)
                                    .size(8.dp)
                                    .background(colors.accent, CircleShape)
                                    .semantics { contentDescription = "Has unread items" },
                            )
                        }
                    }
                }
            }
        }
    }
}
