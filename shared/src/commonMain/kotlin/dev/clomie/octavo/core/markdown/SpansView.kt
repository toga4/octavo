package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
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
import dev.clomie.octavo.core.design.LoadedImage
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.color
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.FormulaResult

@Composable
internal fun Spans(
    spans: List<MarkdownSpan>,
    style: TextStyle,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val code = OctavoTheme.type.metaCode.fontFamily
    val formulas = remember(spans) { spans.mapNotNull { it.formula }.distinct() }
    DrawFormulas(formulas, actions.formulas)
    val shown = spans.shownWith(actions, colors, viewerLoginFor(spans, actions.viewer))
    val marks = actions.find?.marksOf(spans)
    val text =
        remember(shown, colors, code, marks) {
            buildAnnotatedString { appendFound(buildAnnotatedString { append(shown, colors, code) }, marks, colors) }
        }.withLead()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val images = remember(spans, actions) { spans.inlineImages(actions.images) }
    val codeBoxes = remember { TextBoxes(TextLayoutResult::inlineCodeBoxes) }
    val mentionBoxes = remember { TextBoxes(TextLayoutResult::mentionBoxes) }
    Text(
        text,
        modifier.followFound(actions.find, listOf(spans), text) { layout },
        // 差分の中の会話のように、背景より明るい枠の上でも見分けられるように、下の色を透かす
        textModifier =
            Modifier
                .selectsPressedLink(spans) { layout }
                .then(with(codeBoxes) { Modifier.drawBoxes(colors.subtle.copy(alpha = 0.15f)) })
                .then(with(mentionBoxes) { Modifier.drawBoxes(colors.accent.copy(alpha = 0.35f)) }),
        inlineContent =
            images + rememberInlineFormulas(shown.formulas, style) + referenceIcons(shown.references, style),
        onTextLayout = {
            codeBoxes.update(it)
            mentionBoxes.update(it)
            layout = it
        },
        style = style,
    )
}

/** 読んだ画像・数式・参照の結果を当てはめた文 */
internal data class ShownSpans(
    val spans: List<MarkdownSpan>,
    /** 数式を描いた結果 */
    val formulas: Map<Formula, FormulaResult?> = emptyMap(),
    /** 参照した Issue と PR */
    val references: Map<MarkdownReference, ReferencedItem> = emptyMap(),
    /** ログイン中の利用者の名前。null なら、どのメンションも強調しない */
    val login: String? = null,
) {
    fun isOwnMention(span: MarkdownSpan): Boolean = login != null && span.style.mention.equals(login, ignoreCase = true)
}

/**
 * 今までに読んだ結果を当てはめる。読めなかった画像は、場所を空けたままにせず、説明の文を見せる。
 *
 * [login] は、ログイン中の利用者の名前。
 */
internal fun List<MarkdownSpan>.shownWith(
    actions: MarkdownActions,
    colors: OctavoColors,
    login: String? = null,
): ShownSpans {
    val shown =
        map { span ->
            val isFailed = span.image != null && actions.images.isFailed(span.image.urlFor(colors.isDark))
            if (isFailed) span.copy(image = null) else span
        }
    return ShownSpans(
        shown,
        mapNotNull { it.formula }.distinct().associateWith { actions.formulas[it] },
        mapNotNull { span -> span.reference?.let { at -> actions.references[at]?.let { at to it } } }.toMap(),
        login,
    )
}

/** 文字の代わりに絵を置く。[description] は、絵の説明 */
internal fun AnnotatedString.Builder.appendPicture(
    id: String,
    description: String,
) {
    val start = length
    appendInlineContent(id, description)
    addPicture(start)
}

/** [code] は、文の中のコードの書体である */
internal fun AnnotatedString.Builder.append(
    shown: ShownSpans,
    colors: OctavoColors,
    code: FontFamily?,
) {
    // 描けなかった数式は、元の文をコードとして見せる
    val spans = shown.spans.map { if (shown.formulas[it.formula] == FormulaResult.Failed) it.toCode() else it }
    var index = 0
    while (index < spans.size) {
        val codes = spans.drop(index).takeWhile { it.style.isCode }
        if (codes.isEmpty()) {
            append(spans[index], shown, colors, code)
            index++
        } else {
            inlineCode(spans.getOrNull(index - 1)?.text?.lastOrNull(), code) {
                for (span in codes) append(span, shown, colors, code)
            }
            index += codes.size
        }
    }
}

private fun MarkdownSpan.toCode() = copy(style = style.copy(isCode = true), formula = null)

private fun AnnotatedString.Builder.append(
    span: MarkdownSpan,
    shown: ShownSpans,
    colors: OctavoColors,
    code: FontFamily?,
) {
    val style = span.style.toSpanStyle(colors, code)
    val url = span.style.url
    val item = span.reference?.let(shown.references::get)
    val content: AnnotatedString.Builder.() -> Unit = {
        when {
            span.image?.isInline == true -> {
                appendPicture(span.image.url, span.text)
            }

            span.formula != null && shown.formulas[span.formula] != null -> {
                appendPicture(span.formula.inlineId, span.text)
            }

            // すぐに描き終わるため、元の文は見せずに、場所だけを空ける
            span.formula != null -> {
                val start = length
                withStyle(SpanStyle(color = Color.Transparent)) { append(span.text) }
                addPicture(start)
            }

            item != null -> {
                appendReference(span, item, style, colors)
            }

            shown.isOwnMention(span) -> {
                ownMention { withStyle(style.copy(color = colors.text)) { append(span.text) } }
            }

            else -> {
                withStyle(style) { append(span.text) }
            }
        }
    }
    // 見た目は span.style で決める。任せると、参照のアイコンにも下線を引く
    if (url == null) content() else withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle())), content)
}

/** 絵文字などの、文字と同じ行に置く画像 */
private fun List<MarkdownSpan>.inlineImages(records: ImageRecords): Map<String, InlineTextContent> =
    mapNotNull { it.image }.filter { it.isInline }.associate { image ->
        val width = (image.width as MarkdownImage.Length.Dp).value
        // 文字の大きさの設定に合わせて、一緒に大きくなる
        val placeholder = Placeholder(width.sp, checkNotNull(image.height).sp, PlaceholderVerticalAlign.TextCenter)
        image.url to
            InlineTextContent(placeholder) {
                val url = image.urlFor(OctavoTheme.colors.isDark)
                LoadedImage(
                    rememberImageRequest(url, InlineImage),
                    contentDescription = image.description,
                    onState = { state -> records.onState(url, state) },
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
            color = syntax?.color(colors.syntax) ?: if (url != null) colors.accent else Color.Unspecified,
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
    return if (isCode) withScript.copy(fontFamily = code) else withScript
}
