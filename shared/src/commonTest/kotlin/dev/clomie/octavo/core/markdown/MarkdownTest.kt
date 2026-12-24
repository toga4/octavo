package dev.clomie.octavo.core.markdown

import kotlin.test.Test
import kotlin.test.assertEquals

class MarkdownTest {
    @Test
    fun splitsBlocks() {
        val blocks =
            parseMarkdown(
                """
                ## 背景
                <!-- 書き方の説明
                は表示しない -->
                1 行目
                2 行目

                - 項目
                  - 入れ子
                1. 番号
                - [x] 済み
                - [ ] まだ
                > 引用
                ---
                ```kotlin
                - コードの中
                ```
                """.trimIndent(),
            )

        assertEquals(
            listOf(
                MarkdownBlock.Heading(2, text("背景")),
                MarkdownBlock.Paragraph(text("1 行目\n2 行目")),
                MarkdownBlock.ListItem(0, "•", isDone = false, text("項目")),
                MarkdownBlock.ListItem(1, "•", isDone = false, text("入れ子")),
                MarkdownBlock.ListItem(0, "1.", isDone = false, text("番号")),
                MarkdownBlock.ListItem(0, null, isDone = true, text("済み")),
                MarkdownBlock.ListItem(0, null, isDone = false, text("まだ")),
                MarkdownBlock.Quote(text("引用")),
                MarkdownBlock.Divider,
                MarkdownBlock.Code("- コードの中"),
            ),
            blocks,
        )
    }

    @Test
    fun keepsTableAsWritten() {
        assertEquals(
            listOf(MarkdownBlock.Code("| a | b |\n| 1 | 2 |"), MarkdownBlock.Paragraph(text("後ろ"))),
            parseMarkdown("| a | b |\n|---|:-:|\n| 1 | 2 |\n後ろ"),
        )
    }

    @Test
    fun readsFenceWithoutEnd() {
        assertEquals(listOf(MarkdownBlock.Code("a\nb")), parseMarkdown("```\na\nb"))
    }

    @Test
    fun splitsSpans() {
        assertEquals(
            listOf(
                MarkdownSpan("a "),
                MarkdownSpan("太い ", isBold = true),
                MarkdownSpan("x_y", isBold = true, isCode = true),
                MarkdownSpan(" "),
                MarkdownSpan("リンク", url = "https://example.com/1"),
                MarkdownSpan(" "),
                MarkdownSpan("https://example.com/2", url = "https://example.com/2"),
                MarkdownSpan(" "),
                MarkdownSpan("画像", url = "https://example.com/3.png"),
                MarkdownSpan("消した", isStruck = true),
            ),
            spans(
                "a **太い `x_y`** [リンク](https://example.com/1) https://example.com/2 " +
                    "![](https://example.com/3.png)<br>~~消した~~",
            ),
        )
    }

    @Test
    fun keepsHashAttachedToWord() {
        assertEquals(
            listOf(MarkdownBlock.Heading(2, text("Use C#")), MarkdownBlock.Heading(2, text("題名"))),
            parseMarkdown("## Use C#\n## 題名 ##"),
        )
    }

    @Test
    fun linksBadge() {
        assertEquals(
            listOf(MarkdownSpan("build", url = "https://example.com/ci"), MarkdownSpan(" の結果")),
            spans("[![build](https://example.com/badge.svg)](https://example.com/ci) の結果"),
        )
    }

    @Test
    fun ignoresMarkupInCode() {
        assertEquals(listOf(MarkdownSpan("**a** <b>", isCode = true)), spans("`**a** <b>`"))
    }

    private fun spans(source: String) = (parseMarkdown(source).single() as MarkdownBlock.Paragraph).content

    private fun text(value: String) = listOf(MarkdownSpan(value))
}
