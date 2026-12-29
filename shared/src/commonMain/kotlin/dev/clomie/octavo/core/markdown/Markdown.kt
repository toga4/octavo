package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.github.RepositoryRef

/** GitHub が HTML にした Markdown の、1 つのまとまり */
sealed interface MarkdownBlock {
    data class Heading(
        val level: Int,
        val text: List<MarkdownSpan>,
        /** URL の `#` の後ろで、この見出しを指す名前。GitHub が名前を付けない本文では null */
        val id: String? = null,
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
        /** 脚注の番号のリンクが、`#` の後ろで指す名前。脚注ではない項目には無い */
        val id: String? = null,
    )

    /** 項目の行頭の印 */
    sealed interface Marker {
        data object Bullet : Marker

        data class Number(
            val value: Int,
        ) : Marker

        /** チェックボックス。[index] は、本文の上から数えた番号 */
        data class Task(
            val isDone: Boolean,
            val index: Int,
        ) : Marker

        /** 用語の説明のように、字下げだけをする項目 */
        data object None : Marker
    }

    /** 続いて並ぶ画像 */
    data class Images(
        val images: List<MarkdownImage>,
        val alignment: MarkdownAlignment = MarkdownAlignment.Start,
    ) : MarkdownBlock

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
        /** 変更の提案なら、その中身。取り込んでもコードが変わらない提案では null */
        val suggestion: Suggestion? = null,
    ) : MarkdownBlock

    /** レビューのコメントで提案された変更。[before] の行を [after] の行に置き換える */
    data class Suggestion(
        val before: String,
        val after: String,
    )

    /** Mermaid の図。[code] は、図を描けないときに見せる元の文 */
    data class Diagram(
        val code: Code,
    ) : MarkdownBlock

    /** 文から分けて、大きく見せる数式 */
    data class Equation(
        val formula: Formula,
    ) : MarkdownBlock {
        /** 数式を描けないときに見せる元の文 */
        val code =
            Code(formula.source.lines().map { CodeLine(listOf(MarkdownSpan(it))) }, formula.source)
    }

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

/** 入れ子の中身。画面に並ぶ順に返す */
internal fun MarkdownBlock.nested(): List<List<MarkdownBlock>> =
    when (this) {
        is MarkdownBlock.Items -> items.map { it.content }

        is MarkdownBlock.Footnotes -> notes.map { it.content }

        is MarkdownBlock.Table -> rows.flatten().map { it.content }

        is MarkdownBlock.Quote -> listOf(content)

        is MarkdownBlock.Alert -> listOf(content)

        is MarkdownBlock.Details -> listOf(content)

        is MarkdownBlock.Heading,
        is MarkdownBlock.Paragraph,
        is MarkdownBlock.Images,
        is MarkdownBlock.Code,
        is MarkdownBlock.Diagram,
        is MarkdownBlock.Equation,
        MarkdownBlock.Divider,
        -> emptyList()
    }

enum class MarkdownAlignment { Start, Center, End }

/** 同じ見た目が続く文字 */
data class MarkdownSpan(
    val text: String,
    val style: MarkdownStyle = MarkdownStyle(),
    /** 文の中に置く画像。[text] は、画像の説明 */
    val image: MarkdownImage? = null,
    /** 文の中に置く数式。[text] は、描けないときに見せる元の文 */
    val formula: Formula? = null,
    /** 題名に置き換えて見せる、Issue か PR への参照。[text] は、`#番号` などの元の文 */
    val reference: MarkdownReference? = null,
) {
    val isText: Boolean get() = image == null && formula == null && reference == null
}

/** 本文が参照する Issue か PR。どちらであるかは、読むまで分からない */
data class MarkdownReference(
    val repository: RepositoryRef,
    val number: Int,
)

data class MarkdownImage(
    val url: String,
    val description: String,
    /** 暗い配色のときに見せる画像。同じ画像を見せるなら null */
    val darkUrl: String? = null,
    val width: Length? = null,
    /** 高さの指定 (dp) */
    val height: Int? = null,
    /** 押したときに開く URL。null なら、画像を拡大する */
    val link: String? = null,
) {
    /** 幅の指定 */
    sealed interface Length {
        data class Dp(
            val value: Int,
        ) : Length

        /** 画面の幅に対する割合 */
        data class Fraction(
            val value: Float,
        ) : Length
    }

    /** 絵文字のように、文字と同じ行に置く小さい画像 */
    val isInline: Boolean
        get() = height != null && height <= INLINE_HEIGHT && width is Length.Dp

    private companion object {
        const val INLINE_HEIGHT = 24
    }
}

data class MarkdownStyle(
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isStruck: Boolean = false,
    val isCode: Boolean = false,
    val script: Script? = null,
    val syntax: SyntaxSpan.Kind? = null,
    val url: String? = null,
    /** メンションした利用者の名前。`@` を含まない */
    val mention: String? = null,
) {
    /** 上付きと下付き */
    enum class Script { Superscript, Subscript }
}

/** 見出しを除いた、初めの段落か項目の文。無ければ空 */
fun List<MarkdownBlock>.firstText(): String =
    firstNotNullOfOrNull { block ->
        when (block) {
            is MarkdownBlock.Paragraph -> block.text.joinToString("") { it.text }.trim()
            is MarkdownBlock.Items -> block.items.firstNotNullOfOrNull { it.content.firstText().ifEmpty { null } }
            else -> null
        }?.ifEmpty { null }
    }.orEmpty()
