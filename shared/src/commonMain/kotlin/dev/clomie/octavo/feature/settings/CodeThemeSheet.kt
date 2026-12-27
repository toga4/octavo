package dev.clomie.octavo.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.design.BottomSheet
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.colors

/** コードの配色を、差分の見本を見て選ぶ画面。下から開く */
@Composable
internal fun CodeThemeSheet(
    themes: CodeThemes,
    onSelect: (CodeTheme, isDark: Boolean) -> Unit,
    onClose: () -> Unit,
) = BottomSheet(onClose) {
    // 今の画面の配色から選び始める
    val isDarkNow = OctavoTheme.colors.isDark
    var isDark by remember { mutableStateOf(isDarkNow) }
    Row(Modifier.padding(start = ScreenEdge, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SegmentedChoice(
            options = listOf(Segment(true, "Dark"), Segment(false, "Light")),
            selected = isDark,
            onSelect = { isDark = it },
        )
        Spacer(Modifier.weight(1f))
        GlyphButton(Glyph.Close, "Close", onClose)
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .padding(start = ScreenEdge, end = ScreenEdge, top = 8.dp, bottom = 20.dp),
    ) {
        CodeTheme.choices(isDark).chunked(COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { theme ->
                    ThemeCard(
                        theme,
                        CodeThemes(theme, theme).colors(isDark),
                        isSelected = themes.of(isDark) == theme,
                        onClick = { onSelect(theme, isDark) },
                        Modifier.weight(1f),
                    )
                }
                if (row.size < COLUMNS) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** 1 つの配色。[colors] は、見本を描く画面の配色で、今の画面と違うことがある */
@Composable
private fun ThemeCard(
    theme: CodeTheme,
    colors: OctavoColors,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier
        .clip(CardShape)
        .background(colors.background)
        .border(1.5.dp, if (isSelected) OctavoTheme.colors.text else colors.line, CardShape)
        .selectable(isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 8.dp),
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 10.dp),
    ) {
        Text(theme.label, Modifier.weight(1f), style = OctavoTheme.type.label, color = colors.text)
        if (isSelected) GlyphIcon(Glyph.Check, contentDescription = null, size = 14.dp, tint = colors.text)
    }
    Spacer(Modifier.height(4.dp))
    Sample.forEachIndexed { index, line ->
        Text(
            remember(line, colors) { line.toAnnotatedString(columns = null, colors.syntax) },
            style = OctavoTheme.type.code(10.sp),
            color = colors.text,
            maxLines = 1,
            softWrap = false,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        when (index) {
                            REMOVED -> colors.removedBackground
                            ADDED -> colors.addedBackground
                            else -> Color.Transparent
                        },
                    ).padding(horizontal = 10.dp),
        )
    }
}

/** 色を分ける区分を、すべて含む見本 */
private val Sample =
    SourceLine.readAll(
        "Row.kt",
        listOf(
            "// Count columns",
            "fun width(row: Row): Int {",
            "    return row.size + 1",
            "    return count(\"a\") + 12",
            "}",
        ),
    )

private const val REMOVED = 2
private const val ADDED = 3
private const val COLUMNS = 2
private val CardShape = RoundedCornerShape(8.dp)
