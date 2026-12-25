package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.color

@Composable
internal fun Spans(
    spans: List<MarkdownSpan>,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val code = OctavoTheme.type.metaCode.fontFamily
    val text = remember(spans, colors, code) { buildAnnotatedString { append(spans, colors, code) } }
    Text(text, modifier, inlineContent = remember(spans) { spans.inlineImages() }, style = style)
}

/** [code] は、文の中のコードの書体 */
internal fun AnnotatedString.Builder.append(
    spans: List<MarkdownSpan>,
    colors: OctavoColors,
    code: FontFamily?,
) {
    for (span in spans) {
        if (span.image?.isInline == true) {
            appendInlineContent(span.image.url, span.text)
            continue
        }
        val style = span.style.toSpanStyle(colors, code)
        val url = span.style.url
        if (url == null) {
            withStyle(style) { append(span.text) }
        } else {
            withLink(LinkAnnotation.Url(url)) { withStyle(style) { append(span.text) } }
        }
    }
}

/** 絵文字などの、文字と同じ行に置く画像 */
private fun List<MarkdownSpan>.inlineImages(): Map<String, InlineTextContent> =
    mapNotNull { it.image }.filter { it.isInline }.associate { image ->
        val width = (image.width as MarkdownImage.Length.Dp).value
        // 文字の大きさの設定に合わせて、一緒に大きくなる
        val placeholder = Placeholder(width.sp, checkNotNull(image.height).sp, PlaceholderVerticalAlign.TextCenter)
        image.url to
            InlineTextContent(placeholder) {
                AsyncImage(
                    rememberImageRequest(image.urlFor(OctavoTheme.colors.isDark), InlineImage),
                    contentDescription = image.description,
                    modifier = Modifier.fillMaxSize(),
                )
            }
    }

private fun MarkdownStyle.toSpanStyle(
    colors: OctavoColors,
    code: FontFamily?,
): SpanStyle {
    val decorations =
        listOfNotNull(
            TextDecoration.LineThrough.takeIf { isStruck },
            TextDecoration.Underline.takeIf { url != null },
        )
    val style =
        SpanStyle(
            color = syntax?.color(colors) ?: if (url != null) colors.keyword else Color.Unspecified,
            fontWeight = FontWeight.SemiBold.takeIf { isBold },
            fontStyle = FontStyle.Italic.takeIf { isItalic },
            textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
        )
    val withScript =
        when (script) {
            null -> style
            MarkdownStyle.Script.Superscript -> style.copy(fontSize = 0.8.em, baselineShift = BaselineShift.Superscript)
            MarkdownStyle.Script.Subscript -> style.copy(fontSize = 0.8.em, baselineShift = BaselineShift.Subscript)
        }
    return if (isCode) withScript.copy(fontFamily = code, background = colors.raised) else withScript
}
