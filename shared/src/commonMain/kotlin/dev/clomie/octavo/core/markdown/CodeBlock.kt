package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine.Change

/** コード。長い行は折り返さず、横に送って読む */
@Composable
internal fun CodeBlock(
    code: MarkdownBlock.Code,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(colors.surface)) {
        if (code.title.isNotEmpty()) {
            Spans(code.title, type.meta, Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            HorizontalDivider(color = colors.line)
        }
        Box {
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
                val style = type.code(11.5.sp)
                if (code.lines.any { it.number != null }) {
                    Text(
                        code.lines.joinToString("\n") { it.number?.toString().orEmpty() },
                        style = style.copy(textAlign = TextAlign.End),
                        color = colors.subtle,
                        modifier = Modifier.padding(start = 10.dp, top = VerticalPadding, bottom = VerticalPadding),
                    )
                }
                Text(
                    remember(code, colors) { code.lines.toAnnotatedString(colors) },
                    style = style,
                    softWrap = false,
                    onTextLayout = { layout = it },
                    modifier =
                        Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 10.dp, top = VerticalPadding, end = 38.dp, bottom = VerticalPadding),
                )
            }
            CopyButton(code.source, actions.onCopy, Modifier.align(Alignment.TopEnd))
        }
    }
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
        if (isCopied) "コピーした" else "コードをコピー",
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

private fun List<CodeLine>.toAnnotatedString(colors: OctavoColors): AnnotatedString =
    buildAnnotatedString {
        this@toAnnotatedString.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            val start = length
            append(line.text, colors, code = null)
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

private val VerticalPadding = 6.dp
