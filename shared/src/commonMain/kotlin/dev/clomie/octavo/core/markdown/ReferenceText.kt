package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import dev.clomie.octavo.core.code.markSkipped
import dev.clomie.octavo.core.design.CENTER_HEIGHT
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme

/** 参照を、GitHub の Web と同じく、状態のアイコン・題名・薄い `#番号` の順に書く */
internal fun AnnotatedString.Builder.appendReference(
    span: MarkdownSpan,
    item: ReferencedItem,
    style: SpanStyle,
    colors: OctavoColors,
) {
    val reference = span.reference ?: return
    val start = length
    appendPicture(reference.inlineId, item.look(colors).label)
    append(NO_BREAK_SPACE)
    markSkipped(start..<length)
    withStyle(style) { append(item.title) }
    val quiet =
        style.copy(color = colors.subtle, fontWeight = FontWeight.Normal, textDecoration = TextDecoration.None)
    markSkipped(length..length, original = " ")
    withStyle(quiet) { append(NO_BREAK_SPACE + span.text) }
}

/** [appendReference] が場所を空けた所に描く、状態のアイコン */
@Composable
internal fun referenceIcons(
    references: Map<MarkdownReference, ReferencedItem>,
    style: TextStyle,
): Map<String, InlineTextContent> {
    val colors = OctavoTheme.colors
    val size = with(LocalDensity.current) { (style.fontSize * ICON_SIZE).toDp() }
    // 字の高さと同じ場所をベースラインの上に取ると、アイコンと字の中心がそろう。アイコンは、その場所からはみ出して描く
    val place = Placeholder(ICON_SIZE.em, (CENTER_HEIGHT * 2).em, PlaceholderVerticalAlign.AboveBaseline)
    return references.entries.associate { (reference, item) ->
        val look = item.look(colors)
        reference.inlineId to
            InlineTextContent(place) {
                GlyphIcon(look.glyph, look.label, Modifier.requiredSize(size), size, tint = look.color)
            }
    }
}

private val MarkdownReference.inlineId: String get() = "reference:$repository#$number"

/** 文字の大きさに対する、アイコンの大きさ */
private const val ICON_SIZE = 1.15f

/** アイコンと題名、題名と番号の間で、行を折り返さない */
private const val NO_BREAK_SPACE = "\u00A0"
