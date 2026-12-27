package dev.clomie.octavo.feature.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.HorizontalOffset
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SidewaysBox
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.FindMarks
import dev.clomie.octavo.core.find.FindScroll
import dev.clomie.octavo.core.find.addHighlight
import dev.clomie.octavo.core.find.revealShown

/**
 * ログの 1 行。左に、ステップの中での行番号を付ける。探している言葉に、[marks] の色を付ける。
 *
 * [sideways] があれば、折り返さずに横に送る。
 */
@Composable
internal fun LogLineView(
    row: LogRow.Line,
    marks: FindMarks?,
    scroll: FindScroll,
    sideways: HorizontalOffset?,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.code(11.sp)
    val line = row.line
    val isError = line.isCause || line.kind == LogLine.Kind.Error
    val isHeading = line.kind == LogLine.Kind.Group
    val text = remember(row, marks, colors) { row.toText(marks, colors) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val isShown = marks?.shown != null
    val background =
        when {
            isError -> colors.removedBackground
            isShown -> colors.raised
            else -> Color.Transparent
        }
    val toggle =
        if (isHeading) {
            Modifier.clickable(
                onClickLabel = if (row.isOpen) "Collapse" else "Expand",
                role = Role.Button,
                onClick = onToggle,
            )
        } else {
            Modifier
        }
    val reveal = Modifier.revealShown(text, { layout }, scroll, sideways)
    Row(
        modifier
            .fillMaxWidth()
            .then(reveal)
            .background(background)
            .then(toggle),
    ) {
        // コピーする文に、行番号を含めない
        DisableSelection {
            Text(
                "${row.position.index + 1}",
                style = style,
                color = if (isShown) colors.text else colors.subtle,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(38.dp).padding(end = 9.dp).clearAndSetSemantics {},
            )
        }
        val color = line.color(colors)
        if (sideways == null) {
            Text(
                text,
                Modifier.weight(1f).padding(end = 10.dp),
                style = style,
                color = color,
                onTextLayout = { layout = it },
            )
        } else {
            SidewaysLine(text, style, color, sideways, { layout = it }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SidewaysLine(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    sideways: HorizontalOffset,
    onTextLayout: (TextLayoutResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    SidewaysBox(sideways, modifier) {
        Text(
            if (text.length > MAX_LENGTH) text.subSequence(0, MAX_LENGTH) + AnnotatedString("…") else text,
            Modifier.padding(end = 10.dp),
            style = style,
            color = color,
            softWrap = false,
            maxLines = 1,
            onTextLayout = onTextLayout,
        )
    }
}

/** 横に送る行で見せる文字数。これより長い行は 1 行で描けないことがある。折り返すと、最後まで読める */
private const val MAX_LENGTH = 3000

private fun LogLine.color(colors: OctavoColors): Color =
    when (kind) {
        LogLine.Kind.Error -> colors.removed
        LogLine.Kind.Warning -> colors.warning
        LogLine.Kind.Notice, LogLine.Kind.Group, LogLine.Kind.Command, LogLine.Kind.ToolCommand -> colors.accent
        LogLine.Kind.Debug -> colors.done
        LogLine.Kind.Plain -> if (isCause) colors.removed else colors.text
    }

private fun LogRow.Line.toText(
    marks: FindMarks?,
    colors: OctavoColors,
): AnnotatedString {
    val mark =
        if (line.kind == LogLine.Kind.Group) {
            if (isOpen) "▴ " else "▾ "
        } else {
            ""
        }
    val prefix = mark + line.kind.label
    return buildAnnotatedString {
        append(prefix)
        readAnsi(line.text).forEach { run ->
            val weight = if (run.isBold) FontWeight.Bold else null
            withStyle(SpanStyle(color = run.color?.of(colors) ?: Color.Unspecified, fontWeight = weight)) {
                append(run.text)
            }
        }
        marks?.highlightsIn(line.plain, colors)?.forEach { highlight ->
            // 空の行のエラーには、付ける文字が無い
            val end = (prefix.length + highlight.range.last).coerceAtMost(length - 1)
            addHighlight(highlight, prefix.length + highlight.range.first..end)
        }
    }
}

/** 読みにくい黒と白は、普通の文字の色で見せる */
private fun AnsiColor.of(colors: OctavoColors): Color =
    when (this) {
        AnsiColor.Red -> colors.removed
        AnsiColor.Green -> colors.added
        AnsiColor.Yellow -> colors.warning
        AnsiColor.Blue, AnsiColor.Cyan -> colors.accent
        AnsiColor.Magenta -> colors.done
        AnsiColor.Black -> colors.subtle
        AnsiColor.White -> colors.text
    }
