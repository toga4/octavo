package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.diff.tabRuns

/** 1 つのファイルの行に共通する見せ方 */
class FileLayout(
    val metrics: CodeMetrics,
    val gutterWidth: Dp,
    /** いちばん長い行の幅 (px) */
    val contentWidth: Float,
    /** 折り返す文字数。横に送るときは null */
    val columns: Int?,
    /** 横に送った量。折り返すときは null */
    val offset: HorizontalOffset?,
    /** 一覧の状態を、行に伝える */
    val hooks: LineHooks,
)

/** 行が一覧の状態に頼る 2 つの操作 */
class LineHooks(
    /** 選んだ範囲の最後の行 (名前) の高さを、範囲のつまみの位置のために伝える */
    val onMeasured: (key: String, height: Int) -> Unit,
    /** 行の文字を選んでいる */
    val isSelectingText: () -> Boolean,
)

@Composable
fun CodeLine(
    row: DiffRow.Line,
    layout: FileLayout,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val kind = row.line.kind
    val text =
        remember(row, layout.columns, isSelected, colors) {
            val columns = if (row.line.hasNewline) layout.columns else layout.columns?.minus(NO_NEWLINE_COLUMNS)
            row.toAnnotatedString(columns, showsEmphasis = !isSelected, colors)
        }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.markBackground else kind.background(colors))
            .drawBehind {
                if (isSelected) drawRect(colors.mark, size = Size(layout.gutterWidth.toPx(), size.height))
            }.tapLine("行を選ぶ", layout.hooks.isSelectingText, onClick)
            .semantics { selected = isSelected },
    ) {
        DisableSelection {
            Text(
                text = "${row.line.newNumber ?: row.line.oldNumber}${kind.sign}",
                style = layout.metrics.style,
                color = if (isSelected) colors.onMark else kind.gutterColor(colors),
                textAlign = TextAlign.End,
                softWrap = false,
                maxLines = 1,
                modifier = Modifier.width(layout.gutterWidth).padding(end = 4.dp),
            )
        }
        CodeText(text, layout, Modifier.weight(1f))
        if (!row.line.hasNewline) {
            GlyphIcon(
                Glyph.NoNewline,
                "末尾に改行が無い",
                Modifier.align(Alignment.Bottom),
                size = 14.dp,
                tint = colors.subtle,
            )
        }
    }
}

@Composable
private fun CodeText(
    text: AnnotatedString,
    layout: FileLayout,
    modifier: Modifier = Modifier,
) {
    val offset = layout.offset
    if (offset == null) {
        Text(text, modifier, OctavoTheme.colors.text, style = layout.metrics.style)
        return
    }
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { offset.updateBounds(layout.contentWidth, it.width.toFloat()) }
            .scrollable(offset.scrollable, Orientation.Horizontal),
    ) {
        Text(
            text = text,
            style = layout.metrics.style,
            color = OctavoTheme.colors.text,
            softWrap = false,
            maxLines = 1,
            modifier =
                Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = -offset.value },
        )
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
                .clickable(enabled = !isLoading, onClickLabel = "省いた行を開く", role = Role.Button, onClick = onClick)
                .heightIn(min = 20.dp),
    ) {
        Box(Modifier.width(layout.gutterWidth).padding(end = 4.dp), contentAlignment = Alignment.CenterEnd) {
            GlyphIcon(
                if (isLoading) Glyph.Running else Glyph.Unfold,
                contentDescription = null,
                size = 12.dp,
                tint = colors.subtle,
                strokeWidth = 2.4f,
            )
        }
        Text(gap.hidden?.toString().orEmpty(), style = layout.metrics.style, color = colors.subtle)
    }
}

private val DiffLine.Kind.sign: Char
    get() =
        when (this) {
            DiffLine.Kind.Context -> ' '
            DiffLine.Kind.Added -> '+'
            DiffLine.Kind.Removed -> '−'
        }

private fun DiffLine.Kind.background(colors: OctavoColors): Color =
    when (this) {
        DiffLine.Kind.Context -> colors.background
        DiffLine.Kind.Added -> colors.addedBackground
        DiffLine.Kind.Removed -> colors.removedBackground
    }

private fun DiffLine.Kind.gutterColor(colors: OctavoColors): Color =
    when (this) {
        DiffLine.Kind.Context -> colors.subtle
        DiffLine.Kind.Added -> colors.added
        DiffLine.Kind.Removed -> colors.removed
    }

/** 行の画面に見せる文字。元のコードの文字に戻すための印 ([toSourceText]) を付ける */
internal fun DiffRow.Line.toAnnotatedString(
    columns: Int?,
    showsEmphasis: Boolean,
    colors: OctavoColors,
): AnnotatedString {
    val shown = shownText()
    val wrapped = if (columns == null) WrappedText(shown, emptyList(), 0) else wrapLine(shown, columns)
    val emphasisColor = if (line.kind == DiffLine.Kind.Removed) colors.removedEmphasis else colors.addedEmphasis
    return buildAnnotatedString {
        append(wrapped.text)
        wrapped.inserted.forEach(::markSkipped)
        // 切った行の「…」は、元のコードに無い
        if (isTruncated) wrapped.ranges(shown.length - 1, shown.length).forEach(::markSkipped)
        val body = if (isTruncated) shown.length - 1 else shown.length
        line.text.tabRuns().forEachIndexed { index, run ->
            wrapped.ranges(run.first, minOf(run.last + 1, body)).filterNot { it.isEmpty() }.forEach {
                markTab(it, index)
            }
        }
        emphasis.takeIf { showsEmphasis }.orEmpty().forEach { range ->
            wrapped.ranges(range.first, range.last + 1).forEach {
                addStyle(SpanStyle(background = emphasisColor), it.first, it.last + 1)
            }
        }
        syntax.forEach { span ->
            wrapped.ranges(span.start, span.end).forEach {
                addStyle(SpanStyle(color = span.kind.color(colors)), it.first, it.last + 1)
            }
        }
    }
}

private fun SyntaxSpan.Kind.color(colors: OctavoColors): Color =
    when (this) {
        SyntaxSpan.Kind.Keyword -> colors.keyword
        SyntaxSpan.Kind.Type -> colors.type
        SyntaxSpan.Kind.Comment -> colors.comment
    }

/** [Glyph.NoNewline] を置くために空ける文字数 */
private const val NO_NEWLINE_COLUMNS = 3
