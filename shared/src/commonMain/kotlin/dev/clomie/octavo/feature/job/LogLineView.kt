package dev.clomie.octavo.feature.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** ログの 1 行。左に、ステップの中での行番号を付ける。探している [word] に色を付ける */
@Composable
internal fun LogLineView(
    row: LogRow.Line,
    word: String,
    /** 今、見せるように移ってきた行 */
    isTarget: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.code(11.sp)
    val line = row.line
    val isError = line.isCause || line.kind == LogLine.Kind.Error
    val isHeading = line.kind == LogLine.Kind.Group
    val text = remember(row, word, colors) { row.toText(word, colors) }
    val background =
        when {
            isError -> colors.removedBackground
            isTarget -> colors.raised
            else -> Color.Transparent
        }
    val toggle =
        if (isHeading) {
            Modifier.clickable(
                onClickLabel = if (row.isOpen) "たたむ" else "開く",
                role = Role.Button,
                onClick = onToggle,
            )
        } else {
            Modifier
        }
    Row(modifier.fillMaxWidth().background(background).then(toggle)) {
        // コピーする文に、行番号を含めない
        DisableSelection {
            Text(
                "${row.position.index + 1}",
                style = style,
                color = if (isTarget) colors.text else colors.subtle,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(38.dp).padding(end = 9.dp).clearAndSetSemantics {},
            )
        }
        Text(text, style = style, color = line.color(colors), modifier = Modifier.weight(1f).padding(end = 10.dp))
    }
}

private fun LogLine.color(colors: OctavoColors): Color =
    when (kind) {
        LogLine.Kind.Error -> colors.removed
        LogLine.Kind.Warning -> colors.warning
        LogLine.Kind.Notice, LogLine.Kind.Group, LogLine.Kind.Command, LogLine.Kind.ToolCommand -> colors.keyword
        LogLine.Kind.Debug -> colors.type
        LogLine.Kind.Plain -> if (isCause) colors.removed else colors.text
    }

private fun LogRow.Line.toText(
    word: String,
    colors: OctavoColors,
): AnnotatedString {
    val mark =
        if (line.kind == LogLine.Kind.Group) {
            if (isOpen) "▾ " else "▸ "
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
        for (start in placesOf(word, line.plain)) {
            val range = prefix.length + start
            addStyle(SpanStyle(background = colors.markBackground, color = colors.text), range, range + word.length)
        }
    }
}

/** 読みにくい黒と白は、普通の文字の色で見せる */
private fun AnsiColor.of(colors: OctavoColors): Color =
    when (this) {
        AnsiColor.Red -> colors.removed
        AnsiColor.Green -> colors.added
        AnsiColor.Yellow -> colors.warning
        AnsiColor.Blue, AnsiColor.Cyan -> colors.keyword
        AnsiColor.Magenta -> colors.type
        AnsiColor.Black -> colors.subtle
        AnsiColor.White -> colors.text
    }

/** [text] の中で [word] が始まる位置。大文字と小文字を区別しない */
private fun placesOf(
    word: String,
    text: String,
): List<Int> {
    if (word.isEmpty()) return emptyList()
    return generateSequence(text.indexOf(word, ignoreCase = true)) {
        text.indexOf(word, it + word.length, ignoreCase = true)
    }.takeWhile { it >= 0 }
        .toList()
}
