package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme

@Composable
fun MarkdownView(
    source: String,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(source) { parseMarkdown(source) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        blocks.forEach { Block(it) }
    }
}

@Composable
private fun Block(block: MarkdownBlock) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val body = type.body.copy(lineHeight = 21.sp)
    when (block) {
        is MarkdownBlock.Heading -> {
            Spans(
                block.content,
                if (block.level <= 2) type.heading.copy(fontSize = 15.sp) else type.heading,
                Modifier.padding(top = 5.dp),
            )
        }

        is MarkdownBlock.Paragraph -> {
            Spans(block.content, body)
        }

        is MarkdownBlock.ListItem -> {
            Row(Modifier.padding(start = 14.dp * block.depth)) {
                if (block.marker == null) {
                    CheckMark(block.isDone, Modifier.padding(top = 2.dp, end = 7.dp))
                } else {
                    Text(block.marker, style = body, modifier = Modifier.widthIn(min = 17.dp).padding(end = 5.dp))
                }
                Spans(block.content, body)
            }
        }

        is MarkdownBlock.Quote -> {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(colors.line))
                Spans(block.content, body.copy(color = colors.subtle), Modifier.padding(start = 9.dp))
            }
        }

        is MarkdownBlock.Code -> {
            Text(
                block.text,
                style = type.code(11.sp),
                softWrap = false,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(colors.surface, RoundedCornerShape(6.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }

        MarkdownBlock.Divider -> {
            HorizontalDivider(Modifier.padding(vertical = 5.dp), color = colors.line)
        }
    }
}

@Composable
private fun Spans(
    spans: List<MarkdownSpan>,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val code = OctavoTheme.type.code(style.fontSize)
    Text(remember(spans, colors, code) { spans.toAnnotatedString(colors, code) }, modifier, style = style)
}

private fun List<MarkdownSpan>.toAnnotatedString(
    colors: OctavoColors,
    code: TextStyle,
): AnnotatedString =
    buildAnnotatedString {
        for (span in this@toAnnotatedString) {
            val style =
                SpanStyle(
                    color = if (span.url != null) colors.keyword else Color.Unspecified,
                    fontWeight = if (span.isBold) FontWeight.SemiBold else null,
                    fontFamily = if (span.isCode) code.fontFamily else null,
                    background = if (span.isCode) colors.raised else Color.Unspecified,
                    textDecoration = if (span.isStruck) TextDecoration.LineThrough else null,
                )
            val url = span.url
            if (url == null) {
                withStyle(style) { append(span.text) }
            } else {
                withLink(LinkAnnotation.Url(url)) { withStyle(style) { append(span.text) } }
            }
        }
    }
