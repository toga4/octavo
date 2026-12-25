package dev.clomie.octavo.core.label

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme

/** ラベルを並べた行 */
@Composable
fun LabelsLine(
    labels: List<Label>,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().heightIn(min = 35.dp).padding(vertical = 6.dp),
    ) {
        GlyphIcon(Glyph.Tag, "ラベル", tint = colors.subtle)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            labels.forEach { LabelChip(it) }
        }
    }
}

/** リポジトリで設定した色で描く。色が読めなかったラベルは、画面の配色の灰色で描く */
@Composable
private fun LabelChip(label: Label) {
    val colors = OctavoTheme.colors
    val style = label.color?.style(colors.isDark) ?: LabelStyle(colors.raised, colors.text, Color.Transparent)
    Text(
        label.name,
        style = OctavoTheme.type.body.copy(fontSize = 12.sp),
        color = style.content,
        modifier =
            Modifier
                .background(style.background, CircleShape)
                .border(1.dp, style.border, CircleShape)
                .padding(horizontal = 9.dp, vertical = 1.dp),
    )
}
