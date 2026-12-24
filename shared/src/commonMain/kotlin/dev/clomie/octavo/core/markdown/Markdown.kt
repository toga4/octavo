package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.diff.SyntaxSpan

/** GitHub が HTML にした Markdown の、1 つのまとまり */
sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val text: List<MarkdownSpan>,
    ) : MarkdownBlock

    data class Paragraph(
        val text: List<MarkdownSpan>,
        val alignment: MarkdownAlignment = MarkdownAlignment.Start,
    ) : MarkdownBlock

    /** 箇条書き。[isLoose] は、項目の間を空けて書いてあることを示す */
    data class Items(
        val items: List<Item>,
        val isLoose: Boolean = false,
    ) : MarkdownBlock

    data class Item(
        val marker: Marker,
        val content: List<MarkdownBlock>,
    )

    /** 項目の行頭の印 */
    sealed interface Marker {
        data object Bullet : Marker

        data class Number(
            val value: Int,
        ) : Marker

        data class Task(
            val isDone: Boolean,
        ) : Marker

        /** 用語の説明のように、字下げだけをする項目 */
        data object None : Marker
    }

    data class Table(
        val rows: List<List<Cell>>,
    ) : MarkdownBlock

    data class Cell(
        val content: List<MarkdownBlock>,
        val isHeader: Boolean = false,
    )

    data class Quote(
        val content: List<MarkdownBlock>,
    ) : MarkdownBlock

    /** `[!NOTE]` などの囲み */
    data class Alert(
        val kind: Kind,
        val content: List<MarkdownBlock>,
    ) : MarkdownBlock {
        enum class Kind { Note, Tip, Important, Warning, Caution }
    }

    /** 折りたためる文 */
    data class Details(
        val summary: List<MarkdownSpan>,
        val isOpen: Boolean,
        val content: List<MarkdownBlock>,
    ) : MarkdownBlock

    /**
     * コード。変更の提案と、リンク先のコードの埋め込みも含む。
     *
     * [source] は、コピーするときの文字。
     */
    data class Code(
        val lines: List<CodeLine>,
        val source: String,
        /** 埋め込んだコードの、ファイルへのリンク */
        val title: List<MarkdownSpan> = emptyList(),
    ) : MarkdownBlock

    data class CodeLine(
        val text: List<MarkdownSpan>,
        val change: Change? = null,
        /** 埋め込んだコードの行番号 */
        val number: Int? = null,
    ) {
        enum class Change { Added, Removed }
    }

    data class Footnotes(
        val notes: List<Item>,
    ) : MarkdownBlock

    data object Divider : MarkdownBlock
}

enum class MarkdownAlignment { Start, Center, End }

/** 同じ見た目が続く文字 */
data class MarkdownSpan(
    val text: String,
    val style: MarkdownStyle = MarkdownStyle(),
)

data class MarkdownStyle(
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isStruck: Boolean = false,
    val isCode: Boolean = false,
    val script: Script? = null,
    val syntax: SyntaxSpan.Kind? = null,
    val url: String? = null,
) {
    /** 上付きと下付き */
    enum class Script { Superscript, Subscript }
}
