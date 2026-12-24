package dev.clomie.octavo.core.diff

/** 構文の色分けの範囲 */
data class SyntaxSpan(
    val start: Int,
    val end: Int,
    val kind: Kind,
) {
    enum class Kind { Keyword, Type, Comment }
}

/**
 * 行の単位で構文を色分けする。
 *
 * 差分はコードの断片なので、言語の構文を正しくは解析できない。
 * コメント・文字列・キーワード・大文字で始まる名前だけを見分け、1 つの Hunk の中では複数行のコメントと文字列を追う。
 */
class Syntax internal constructor(
    private val keywords: Set<String>,
    private val lineComments: List<String>,
    private val blockComment: Pair<String, String>? = null,
    private val quotes: List<String> = listOf("\"", "'"),
    private val multilineQuotes: List<String> = emptyList(),
    private val highlightsTypes: Boolean = true,
    private val ignoresCase: Boolean = false,
) {
    /** [lines] を続いたコードとして読み、行ごとの範囲を返す */
    fun highlight(lines: List<String>): List<List<SyntaxSpan>> {
        var open: Open? = null
        return lines.map { line ->
            if (line.length > MAX_LENGTH) return@map emptyList()
            val spans = mutableListOf<SyntaxSpan>()
            var index = 0
            while (index < line.length) {
                val token = open?.let { readOpen(line, index, it) } ?: readToken(line, index)
                if (token.kind != null) spans += SyntaxSpan(index, token.end, token.kind)
                open = token.open
                index = token.end
            }
            spans.joinComments()
        }
    }

    /** 前から続いているコメントか文字列の残りを読む */
    private fun readOpen(
        line: String,
        start: Int,
        open: Open,
    ): Token {
        val kind = if (open.isComment) SyntaxSpan.Kind.Comment else null
        val end = line.indexOf(open.terminator, start)
        return if (end < 0) Token(line.length, kind, open) else Token(end + open.terminator.length, kind)
    }

    private fun readToken(
        line: String,
        start: Int,
    ): Token {
        val char = line[start]
        return readComment(line, start) ?: readString(line, start) ?: when {
            char.isWordStart() -> {
                val end = line.endOfWord(start)
                Token(end, kindOf(line.substring(start, end)))
            }

            // 数の後ろに続く文字 (0xFF など) を、名前として読まない
            char.isDigit() -> {
                Token(line.endOfWord(start))
            }

            else -> {
                Token(start + 1)
            }
        }
    }

    private fun readComment(
        line: String,
        start: Int,
    ): Token? {
        if (blockComment != null && line.startsWith(blockComment.first, start)) {
            val open = Open(blockComment.second, isComment = true)
            return Token(start + blockComment.first.length, SyntaxSpan.Kind.Comment, open)
        }
        val isComment = lineComments.any { line.startsWith(it, start) } && startsComment(line, start)
        return if (isComment) Token(line.length, SyntaxSpan.Kind.Comment) else null
    }

    private fun readString(
        line: String,
        start: Int,
    ): Token? {
        val multiline = multilineQuotes.firstOrNull { line.startsWith(it, start) }
        return when {
            multiline != null -> Token(start + multiline.length, open = Open(multiline, isComment = false))
            quotes.any { line.startsWith(it, start) } -> Token(endOfString(line, start))
            else -> null
        }
    }

    /** `#` は、YAML やシェルでは空白の後ろにあるときだけコメントになる */
    private fun startsComment(
        line: String,
        index: Int,
    ) = line[index] != '#' || index == 0 || line[index - 1].isWhitespace()

    private fun kindOf(word: String): SyntaxSpan.Kind? =
        when {
            (if (ignoresCase) word.lowercase() else word) in keywords -> SyntaxSpan.Kind.Keyword
            word.startsWith('@') -> SyntaxSpan.Kind.Type
            highlightsTypes && word.first().isUpperCase() -> SyntaxSpan.Kind.Type
            else -> null
        }

    /** 閉じていない文字列は、英文のアポストロフィのように文字列でないことがあるため、記号だけを飛ばす */
    private fun endOfString(
        line: String,
        start: Int,
    ): Int {
        val quote = line[start]
        var index = start + 1
        while (index < line.length) {
            when (line[index]) {
                '\\' -> index += 2
                quote -> return index + 1
                else -> index++
            }
        }
        return start + 1
    }

    private fun List<SyntaxSpan>.joinComments(): List<SyntaxSpan> =
        fold(mutableListOf()) { joined, span ->
            val last = joined.lastOrNull()
            if (last != null && last.end == span.start && last.kind == span.kind) {
                joined[joined.lastIndex] = last.copy(end = span.end)
            } else {
                joined += span
            }
            joined
        }

    /** 色分けの単位。[open] は、[end] より後ろにも続くコメントか文字列 */
    private class Token(
        val end: Int,
        val kind: SyntaxSpan.Kind? = null,
        val open: Open? = null,
    )

    /** 終わりの記号まで続くコメントか文字列 */
    private class Open(
        val terminator: String,
        val isComment: Boolean,
    )

    companion object {
        /** これより長い行は、生成されたデータとみなして色分けしない */
        private const val MAX_LENGTH = 2000

        /** ファイル名から言語を選ぶ。知らない言語では null を返す */
        fun of(path: String): Syntax? {
            val name = path.substringAfterLast('/')
            return SyntaxByName[name] ?: SyntaxByExtension[name.substringAfterLast('.', "").lowercase()]
        }
    }
}

private fun Char.isWordStart() = isLetter() || this == '_' || this == '@'

private fun Char.isWordPart() = isLetterOrDigit() || this == '_'

private fun String.endOfWord(start: Int): Int {
    var end = start + 1
    while (end < length && this[end].isWordPart()) end++
    return end
}
