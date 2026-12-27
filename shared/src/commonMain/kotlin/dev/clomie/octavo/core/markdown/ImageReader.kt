package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.markdown.MarkdownImage.Length

/**
 * `img` を読む。[picture] は、配色ごとに画像を変える `picture` の要素で、[link] は、画像を囲むリンクである。
 *
 * ブラウザで開けない画像なら null を返す。
 */
internal fun readImage(
    element: HtmlNode.Element,
    picture: HtmlNode.Element?,
    link: String?,
): MarkdownImage? {
    val url = element.link("src") ?: return null
    return MarkdownImage(
        url = url,
        description = element.attributes["alt"].orEmpty().ifBlank { "Image" },
        darkUrl = picture?.sourceFor("dark"),
        width = element.attributes["width"]?.let(::readLength),
        height = element.attributes["height"]?.toIntOrNull(),
        // GitHub は、リンクの無い画像を、画像そのものへのリンクで囲む
        link = link?.takeIf { it != url },
    )
}

private fun HtmlNode.Element.sourceFor(colorScheme: String): String? {
    val source = find { it.tag == "source" && colorScheme in it.attributes["media"].orEmpty() } ?: return null
    // `srcset` は、URL の後ろに、使う画面の条件を書けて、カンマで並べられる
    val url =
        source.attributes["srcset"]
            .orEmpty()
            .trim()
            .substringBefore(' ')
            .removeSuffix(",")
    return url.takeIf { it.startsWith("https://") }
}

private fun readLength(value: String): Length? {
    val percent = value.removeSuffix("%")
    val number = percent.trim().toFloatOrNull()?.takeIf { it > 0 } ?: return null
    return if (percent.length < value.length) Length.Fraction(minOf(number / 100, 1f)) else Length.Dp(number.toInt())
}

/** 文字と同じ行に置けない大きさの画像を、文から分ける */
internal fun List<MarkdownSpan>.splitImages(alignment: MarkdownAlignment): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val text = mutableListOf<MarkdownSpan>()
    val images = mutableListOf<MarkdownImage>()

    fun endText() {
        val trimmed = text.trimmed()
        if (trimmed.isNotEmpty()) blocks += MarkdownBlock.Paragraph(trimmed, alignment)
        text.clear()
    }

    fun endImages() {
        if (images.isNotEmpty()) blocks += MarkdownBlock.Images(images.toList(), alignment)
        images.clear()
    }

    for (span in this) {
        if (span.image != null && !span.image.isInline) {
            endText()
            images += span.image
        } else {
            // 画像の間の空白と改行だけでは、画像の並びを分けない
            if (span.image != null || span.text.isNotBlank()) endImages()
            if (images.isEmpty()) text += span
        }
    }
    endText()
    endImages()
    return blocks
}
