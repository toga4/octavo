package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.CodeSelectionArea
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.FindMarks
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine.Change
import dev.clomie.octavo.core.settings.LineDisplay

/** コード。コピーのボタンを、右上に重ねる */
@Composable
internal fun CodeBlock(
    code: MarkdownBlock.Code,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(colors.surface)) {
        if (code.title.isNotEmpty()) {
            Spans(code.title, type.meta, actions, Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            HorizontalDivider(color = colors.line)
        }
        WideContent(button = { CopyButton(code.source, actions.onCopy) }) { display ->
            val style = type.code(11.5.sp)
            CodeSelectionArea(remember { SelectionState() }, actions.onCopy) {
                when (display) {
                    LineDisplay.Scroll -> ScrolledCode(code, style, actions.find)
                    LineDisplay.Wrap -> WrappedCode(code, style, actions.find)
                }
            }
        }
    }
}

@Composable
private fun ScrolledCode(
    code: MarkdownBlock.Code,
    style: TextStyle,
    find: MarkdownFind?,
) {
    val colors = OctavoTheme.colors
    // 行の色を、送った先でも端から端まで塗る。そのため、送らない外側に描く
    var layout by remember(code) { mutableStateOf<TextLayoutResult?>(null) }
    Row(
        Modifier.fillMaxWidth().drawBehind {
            code.lines.forEachIndexed { index, line ->
                val color = line.change?.background(colors)
                val text = layout
                if (color != null && text != null && index < text.lineCount) {
                    val top = text.getLineTop(index) + VerticalPadding.toPx()
                    drawRect(
                        color,
                        Offset(0f, top),
                        Size(size.width, text.getLineBottom(index) - text.getLineTop(index)),
                    )
                }
            }
        },
    ) {
        val numbers = code.numbers()
        if (numbers != null) LineNumber(numbers.joinToString("\n"), style, Modifier.padding(vertical = VerticalPadding))
        val marks = code.lines.map { find?.marksOf(it.text) }
        val text = remember(code, colors, marks) { code.lines.toAnnotatedString(marks, colors) }
        Text(
            text,
            style = style,
            softWrap = false,
            onTextLayout = { layout = it },
            modifier =
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = VerticalPadding)
                    .followFound(find, code.lines.map { it.text }, text) { layout },
        )
    }
}

/** 折り返したコード。続きの行は、差分と同じく、元の字下げより深くする */
@Composable
private fun WrappedCode(
    code: MarkdownBlock.Code,
    style: TextStyle,
    find: MarkdownFind?,
) {
    val colors = OctavoTheme.colors
    val numbers = code.numbers()
    Column(Modifier.fillMaxWidth().padding(vertical = VerticalPadding)) {
        code.lines.forEachIndexed { index, line ->
            val marks = find?.marksOf(line.text)
            val text = remember(line, colors, marks) { listOf(line).toAnnotatedString(listOf(marks), colors) }
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            val indent = text.text.takeWhile { it == ' ' }.length + EXTRA_INDENT
            Row(Modifier.fillMaxWidth().background(line.change?.background(colors) ?: Color.Transparent)) {
                if (numbers != null) LineNumber(numbers[index], style)
                Text(
                    text,
                    style =
                        style.copy(
                            textIndent =
                                TextIndent(restLine = (indent.coerceAtMost(MAX_INDENT) * HALF_WIDTH).em),
                        ),
                    onTextLayout = { layout = it },
                    modifier =
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                            .followFound(find, listOf(line.text), text) { layout },
                )
            }
        }
    }
}

@Composable
private fun LineNumber(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) = DisableSelection { Text(text, modifier.padding(start = 10.dp), style, OctavoTheme.colors.subtle, softWrap = false) }

/** 右にそろえた行番号。行番号の無いコードでは null */
private fun MarkdownBlock.Code.numbers(): List<String>? {
    val numbers = lines.map { it.number?.toString().orEmpty() }
    val length = numbers.maxOf { it.length }
    return if (length == 0) null else numbers.map { it.padStart(length) }
}

/** コピーした後は、済んだことを印で示す */
@Composable
private fun CopyButton(
    source: String,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    var isCopied by remember(source) { mutableStateOf(false) }
    GlyphButton(
        if (isCopied) Glyph.Check else Glyph.Copy,
        if (isCopied) "Copied" else "Copy code",
        onClick = {
            onCopy(source)
            isCopied = true
        },
        modifier = modifier,
        size = 34.dp,
        glyphSize = 14.dp,
        tint = if (isCopied) colors.text else colors.subtle,
    )
}

/** [marks] は、行ごとの、探している言葉の色 */
private fun List<CodeLine>.toAnnotatedString(
    marks: List<FindMarks?>,
    colors: OctavoColors,
): AnnotatedString =
    buildAnnotatedString {
        this@toAnnotatedString.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            val start = length
            appendFound(buildAnnotatedString { append(line.text, colors, code = null) }, marks[index], colors)
            // 行頭の `+` と `-` だけに色を付ける
            line.change?.let { addStyle(SpanStyle(color = it.color(colors)), start, start + 1) }
        }
    }

private fun Change.color(colors: OctavoColors): Color =
    when (this) {
        Change.Added -> colors.added
        Change.Removed -> colors.removed
    }

private fun Change.background(colors: OctavoColors): Color =
    when (this) {
        Change.Added -> colors.addedBackground
        Change.Removed -> colors.removedBackground
    }

/** 1 行目が、右上に重ねるコピーのボタンと中心がそろう高さ */
private val VerticalPadding = 8.5.dp
private const val EXTRA_INDENT = 2

/** 字下げの深い行でも、続きを書く幅を残す */
private const val MAX_INDENT = 16

/** 半角の文字の幅 (em) */
private const val HALF_WIDTH = 0.5f
