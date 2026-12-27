package dev.clomie.octavo.feature.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/**
 * ログの 1 行。左に、ステップの中での行番号を付ける。探している [word] に色を付ける。
 *
 * [sideways] があれば、折り返さずに横に送る。
 */
@Composable
internal fun LogLineView(
    row: LogRow.Line,
    word: String,
    /** 今、見せるように移ってきた行なら、その移り先 */
    target: LogTarget?,
    sideways: SidewaysLog?,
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
            target != null -> colors.raised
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
    Row(modifier.fillMaxWidth().background(background).then(toggle)) {
        // コピーする文に、行番号を含めない
        DisableSelection {
            Text(
                "${row.position.index + 1}",
                style = style,
                color = if (target != null) colors.text else colors.subtle,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(38.dp).padding(end = 9.dp).clearAndSetSemantics {},
            )
        }
        val color = line.color(colors)
        if (sideways == null) {
            Text(text, style = style, color = color, modifier = Modifier.weight(1f).padding(end = 10.dp))
        } else {
            SidewaysLine(text, style, color, sideways, { sideways.show(target, word, it) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SidewaysLine(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    sideways: SidewaysLog,
    /** 行を描いた後に、その中の文の位置を伝える */
    onShow: (TextLayoutResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(layout, onShow) { layout?.let(currentOnShow) }
    SidewaysBox(sideways.offset, modifier) {
        Text(
            if (text.length > MAX_LENGTH) text.subSequence(0, MAX_LENGTH) + AnnotatedString("…") else text,
            Modifier.padding(end = 10.dp),
            style = style,
            color = color,
            softWrap = false,
            maxLines = 1,
            onTextLayout = { layout = it },
        )
    }
}

/** 横に送って見せるログ */
@Stable
internal class SidewaysLog {
    val offset = HorizontalOffset()

    /** 最後に見せた移り先。縦に送って同じ行が画面に戻ったときに、横に送った量を戻さない */
    private var shown: LogTarget? = null

    /** 移ってきた行の [word] か、[word] が無ければ行の始まりが見えるように、横に送る */
    fun show(
        target: LogTarget?,
        word: String,
        layout: TextLayoutResult,
    ) {
        if (target == null || target == shown) return
        shown = target
        val text = layout.layoutInput.text.text
        val start = text.indexOf(word, ignoreCase = true).coerceAtLeast(0)
        offset.reveal(
            layout.getHorizontalPosition(start, usePrimaryDirection = true),
            layout.getHorizontalPosition((start + word.length).coerceAtMost(text.length), usePrimaryDirection = true),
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
    word: String,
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
        AnsiColor.Blue, AnsiColor.Cyan -> colors.accent
        AnsiColor.Magenta -> colors.done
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
