package dev.clomie.octavo.core.markdown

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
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
    Text(text, modifier, style = style)
}

/** [code] は、文の中のコードの書体 */
internal fun AnnotatedString.Builder.append(
    spans: List<MarkdownSpan>,
    colors: OctavoColors,
    code: FontFamily?,
) {
    for (span in spans) {
        val style = span.style.toSpanStyle(colors, code)
        val url = span.style.url
        if (url == null) {
            withStyle(style) { append(span.text) }
        } else {
            withLink(LinkAnnotation.Url(url)) { withStyle(style) { append(span.text) } }
        }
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
