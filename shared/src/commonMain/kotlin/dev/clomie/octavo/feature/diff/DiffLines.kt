package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.code.CodeLayout
import dev.clomie.octavo.core.code.NumberedLine
import dev.clomie.octavo.core.code.columns
import dev.clomie.octavo.core.code.placedAt
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Spinner
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.color
import dev.clomie.octavo.core.find.FindMarks
import dev.clomie.octavo.core.find.Highlight

/** 1 つのファイルの行に共通する見せ方 */
class FileLayout(
    val path: String,
    val code: CodeLayout,
    /** 選んだ範囲の最後の行 (名前) の高さを、範囲のつまみの位置のために伝える */
    val onMeasured: (key: String, height: Int) -> Unit,
) {
    val style get() = code.metrics.style
    val gutterWidth get() = code.gutterWidth
}

@Composable
fun CodeLine(
    row: DiffRow.Line,
    layout: FileLayout,
    /** 探している言葉に付ける色 */
    marks: FindMarks?,
    isSelected: Boolean,
    /** 行を押したとき。行を選べない差分では null */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val kind = row.line.kind
    val limit = layout.code.columns
    val text =
        remember(row, limit, marks, isSelected, colors, layout.path) {
            val changed = if (isSelected) emptyList() else row.emphasis.map { Highlight(it, kind.emphasis(colors)) }
            val shown =
                row.code.toAnnotatedString(
                    if (row.line.hasNewline) limit else limit?.minus(NO_NEWLINE_COLUMNS),
                    colors.syntax,
                    changed + marks?.highlightsIn(row.code.findableText, colors).orEmpty(),
                    marksNames = true,
                )
            // 消した行は、変更後のファイルに無い
            row.line.newNumber?.let { shown.placedAt(layout.path, it) } ?: shown
        }
    NumberedLine(
        "${row.line.newNumber ?: row.line.oldNumber}${kind.sign}",
        text,
        layout.code,
        isSelected,
        onClick,
        if (row.isMoved) modifier.semantics { stateDescription = "Moved" } else modifier,
        kind.gutterColor(colors),
        if (row.isMoved) colors.surface else kind.background(colors),
    ) {
        if (!row.line.hasNewline) {
            GlyphIcon(
                Glyph.NoNewline,
                "No newline at end of file",
                Modifier.align(Alignment.Bottom),
                size = 14.dp,
                tint = colors.subtle,
            )
        }
    }
}

/** 省いた行。押すと開く */
@Composable
fun GapLine(
    gap: DiffRow.Gap,
    isLoading: Boolean,
    layout: FileLayout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable(
                    enabled = !isLoading,
                    onClickLabel = "Expand hidden lines",
                    role = Role.Button,
                    onClick = onClick,
                ).heightIn(min = 20.dp),
    ) {
        Box(Modifier.width(layout.gutterWidth).padding(end = 4.dp), contentAlignment = Alignment.CenterEnd) {
            if (isLoading) {
                Spinner(size = 12.dp)
            } else {
                GlyphIcon(Glyph.Unfold, null, size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
            }
        }
        Text(gap.hidden?.toString().orEmpty(), style = layout.style, color = colors.subtle)
    }
}

private val DiffLine.Kind.sign: Char
    get() =
        when (this) {
            DiffLine.Kind.Context -> ' '
            DiffLine.Kind.Added -> '+'
            DiffLine.Kind.Removed -> '-'
        }

private fun DiffLine.Kind.background(colors: OctavoColors): Color =
    when (this) {
        DiffLine.Kind.Context -> colors.background
        DiffLine.Kind.Added -> colors.addedBackground
        DiffLine.Kind.Removed -> colors.removedBackground
    }

private fun DiffLine.Kind.emphasis(colors: OctavoColors): Color =
    if (this == DiffLine.Kind.Removed) colors.removedEmphasis else colors.addedEmphasis

private fun DiffLine.Kind.gutterColor(colors: OctavoColors): Color =
    when (this) {
        DiffLine.Kind.Context -> colors.subtle
        DiffLine.Kind.Added -> colors.added
        DiffLine.Kind.Removed -> colors.removed
    }

/** [Glyph.NoNewline] を置くために空ける文字数 */
private const val NO_NEWLINE_COLUMNS = 3
