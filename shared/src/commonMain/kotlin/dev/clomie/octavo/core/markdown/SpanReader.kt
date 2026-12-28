package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.diff.SyntaxSpan

/** [nodes] を 1 つの文として読む。空白の続きは、HTML の決まりのとおり 1 つにまとめる */
internal fun readSpans(
    nodes: List<HtmlNode>,
    style: MarkdownStyle = MarkdownStyle(),
): List<MarkdownSpan> = SpanBuilder().apply { append(nodes, style) }.build()

private class SpanBuilder {
    private val spans = mutableListOf<MarkdownSpan>()

    /** 直前が空白か、行の始まりか */
    private var endsWithSpace = true

    fun append(
        nodes: List<HtmlNode>,
        style: MarkdownStyle,
    ) {
        for (node in nodes) {
            when (node) {
                is HtmlNode.Text -> append(node.text, style)
                is HtmlNode.Element -> append(node, style)
            }
        }
    }

    private fun append(
        element: HtmlNode.Element,
        style: MarkdownStyle,
    ) {
        val reference = element.reference()
        when {
            element.isHidden() -> {}

            reference != null -> {
                spans += MarkdownSpan(element.text.trim(), element.styleOver(style), reference = reference)
                endsWithSpace = false
            }

            element.tag == "br" -> {
                breakLine()
            }

            element.tag == "img" -> {
                append(readImage(element, picture = null, style.url), style)
            }

            element.tag == "picture" -> {
                append(
                    element.find { it.tag == "img" }?.let { readImage(it, element, style.url) },
                    style,
                )
            }

            element.isFormula() -> {
                spans += MarkdownSpan(element.text.trim(), style, formula = readFormula(element))
                endsWithSpace = false
            }

            element.tag == "video" -> {
                append("Play video", style.copy(url = element.link("src")))
            }

            else -> {
                append(element.children, element.styleOver(style))
            }
        }
    }

    private fun append(
        image: MarkdownImage?,
        style: MarkdownStyle,
    ) {
        if (image == null) return
        spans += MarkdownSpan(image.description, style.copy(url = image.link), image)
        endsWithSpace = false
    }

    private fun append(
        text: String,
        style: MarkdownStyle,
    ) {
        val collapsed = Spaces.replace(text, " ")
        val shown = if (endsWithSpace) collapsed.removePrefix(" ") else collapsed
        if (shown.isEmpty()) return
        spans += MarkdownSpan(shown, style)
        endsWithSpace = shown.last() == ' '
    }

    private fun breakLine() {
        spans.trimEnd { it == ' ' }
        spans += MarkdownSpan("\n")
        endsWithSpace = true
    }

    fun build(): List<MarkdownSpan> = spans.trimmed()

    private companion object {
        /** 改行をしない空白 (`&nbsp;`) は、まとめない */
        val Spaces = Regex("[ \t\r\n\u000C]+")
    }
}

/** 画面に出さない要素。アイコンと、読み上げのためだけの文である */
internal fun HtmlNode.Element.isHidden() =
    tag in HiddenTags || hasClass("sr-only") || "data-footnote-backref" in attributes

/** この要素の中の文の見た目。外側の [style] に重ねる */
internal fun HtmlNode.Element.styleOver(style: MarkdownStyle): MarkdownStyle =
    when (tag) {
        "a" -> style.copy(url = link("href") ?: style.url, mention = readMention())
        "b", "strong", "th" -> style.copy(isBold = true)
        "i", "em" -> style.copy(isItalic = true)
        "del", "s", "strike" -> style.copy(isStruck = true)
        "code", "tt", "kbd", "samp" -> style.copy(isCode = true)
        "sup" -> style.copy(script = MarkdownStyle.Script.Superscript)
        "sub" -> style.copy(script = MarkdownStyle.Script.Subscript)
        "span" -> readSyntax()?.let { style.copy(syntax = it) } ?: style
        else -> style
    }

/** 利用者へのメンションなら、その名前。チームへのメンションは含めない */
private fun HtmlNode.Element.readMention(): String? =
    if (hasClass("user-mention")) text.trim().removePrefix("@") else null

/**
 * [attribute] が指す Web の URL。ページの中の場所や、ブラウザで開けない URL では null。
 *
 * 脚注の番号でだけは、本文の終わりにある脚注を指す `#名前` を返す。
 */
internal fun HtmlNode.Element.link(attribute: String): String? {
    val url = attributes[attribute] ?: return null
    return when {
        "data-footnote-ref" in attributes -> url
        url.startsWith("https://") || url.startsWith("http://") -> url
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> "https://github.com$url"
        else -> null
    }
}

/** 同じ見た目が続く文字を、1 つにまとめる */
internal fun List<MarkdownSpan>.joined(): List<MarkdownSpan> =
    fold(mutableListOf()) { spans, span ->
        val last = spans.lastOrNull()
        if (last != null && last.continuesTo(span)) {
            spans[spans.lastIndex] = MarkdownSpan(last.text + span.text, span.style)
        } else if (span.text.isNotEmpty()) {
            spans += span
        }
        spans
    }

/** 前後の空白と改行を除く */
internal fun List<MarkdownSpan>.trimmed(): List<MarkdownSpan> {
    val spans = dropWhile { it.isText && it.text.isBlank() }.toMutableList()
    spans.trimEnd { it == ' ' || it == '\n' }
    val first = spans.firstOrNull() ?: return emptyList()
    if (first.isText) spans[0] = first.copy(text = first.text.trimStart(' ', '\n'))
    return spans.joined()
}

private fun MarkdownSpan.continuesTo(next: MarkdownSpan) = isText && next.isText && style == next.style

private fun MutableList<MarkdownSpan>.trimEnd(isTrimmed: (Char) -> Boolean) {
    while (isNotEmpty()) {
        val last = removeAt(lastIndex)
        if (!last.isText) {
            this += last
            return
        }
        val text = last.text.trimEnd(isTrimmed)
        if (text.isNotEmpty()) {
            this += last.copy(text = text)
            return
        }
    }
}

private val HiddenTags = setOf("input", "script", "source", "style", "svg", "template")

/** GitHub がコードに付けた色分けを、差分と同じ区分にする。色を分けなければ null を返す */
private fun HtmlNode.Element.readSyntax(): SyntaxSpan.Kind? =
    when {
        hasClass("pl-c") -> SyntaxSpan.Kind.Comment
        hasClass("pl-k") || hasClass("pl-ent") -> SyntaxSpan.Kind.Keyword
        hasClass("pl-s") -> SyntaxSpan.Kind.String
        NameClasses.any(::hasClass) -> readName()
        else -> null
    }

/** GitHub は、型と変数に同じ名前を付け、数・`true`・演算子にも同じ名前を付ける。差分と同じく、書いてある文字で見分ける */
private fun HtmlNode.Element.readName(): SyntaxSpan.Kind? {
    val first = text.firstOrNull() ?: return null
    return when {
        text in Constants -> SyntaxSpan.Kind.Keyword
        first.isUpperCase() -> SyntaxSpan.Kind.Type
        first.isDigit() -> SyntaxSpan.Kind.Number
        first.isLetter() && hasClass("pl-en") -> SyntaxSpan.Kind.Function
        else -> null
    }
}

/** 差分でキーワードとして見せる値 */
private val Constants = setOf("true", "false", "null", "nil", "undefined", "True", "False", "None")

private val NameClasses = listOf("pl-en", "pl-c1", "pl-smi", "pl-v")
