package dev.clomie.octavo.core.diff

/** 構文の色分けの範囲 */
data class SyntaxSpan(
    val start: Int,
    val end: Int,
    val kind: Kind,
) {
    enum class Kind { Keyword, Type, Function, String, Number, Comment }
}

/**
 * 行の単位で構文を色分けする。
 *
 * 差分はコードの断片なので、言語の構文を正しくは解析できない。
 * コメント・文字列・数・キーワード・大文字で始まる名前・括弧の付いた名前だけを見分け、1 つの Hunk の中では複数行のコメントと文字列を追う。
 */
class Syntax internal constructor(
    private val keywords: Set<String>,
    private val lineComments: List<String>,
    private val blockComment: Pair<String, String>? = null,
    private val quotes: List<String> = listOf("\"", "'"),
    private val multilineQuotes: List<String> = emptyList(),
    /** 見分けられないため、地の文と同じ色で見せる区分 */
    private val plain: Set<SyntaxSpan.Kind> = emptySet(),
    private val ignoresCase: Boolean = false,
    /** 名前を定義する書き方。無ければ、名前から定義を探せない */
    private val definitions: List<DefinitionRule> = emptyList(),
) {
    /** 名前から、定義と参照元を探せる */
    val hasDefinitions: Boolean get() = definitions.isNotEmpty()

    /** この言語のファイルの拡張子 */
    val extensions: List<String> by lazy { SyntaxByExtension.filterValues { it === this }.keys.toList() }

    /** [line] の [name] の位置で、名前を定義している */
    fun isDefinition(
        line: String,
        name: IntRange,
    ): Boolean {
        val before = line.substring(0, name.first)
        val after = line.substring(name.last + 1)
        return definitions.any { it.matches(before, after) }
    }

    /** [lines] を続いたコードとして読み、行ごとの範囲を返す */
    fun highlight(lines: List<String>): List<List<SyntaxSpan>> {
        var open: Open? = null
        return lines.map { line ->
            if (line.length > MAX_LENGTH) return@map emptyList()
            val spans = mutableListOf<SyntaxSpan>()
            var index = 0
            while (index < line.length) {
                val token = open?.let { readOpen(line, index, it) } ?: readToken(line, index)
                if (token.kind != null && token.kind !in plain) spans += SyntaxSpan(index, token.end, token.kind)
                open = token.open
                index = token.end
            }
            spans.joined()
        }
    }

    /** 前から続いているコメントか文字列の残りを読む */
    private fun readOpen(
        line: String,
        start: Int,
        open: Open,
    ): Token {
        val end = line.indexOf(open.terminator, start)
        return if (end < 0) Token(line.length, open.kind, open) else Token(end + open.terminator.length, open.kind)
    }

    private fun readToken(
        line: String,
        start: Int,
    ): Token {
        val char = line[start]
        return readComment(line, start) ?: readString(line, start) ?: when {
            char.isWordStart() -> {
                val end = line.endOfWord(start)
                Token(end, kindOf(line.substring(start, end), isCalled = line.getOrNull(end) == '('))
            }

            // 数の後ろに続く文字 (0xFF など) を、名前として読まない
            char.isDigit() -> {
                Token(line.endOfNumber(start), SyntaxSpan.Kind.Number)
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
            val open = Open(blockComment.second, SyntaxSpan.Kind.Comment)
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
            multiline != null -> {
                val open = Open(multiline, SyntaxSpan.Kind.String)
                Token(start + multiline.length, open.kind, open)
            }

            quotes.any { line.startsWith(it, start) } && !line.isApostrophe(start) -> {
                endOfString(line, start)?.let { Token(it, SyntaxSpan.Kind.String) } ?: Token(start + 1)
            }

            else -> {
                null
            }
        }
    }

    /** `#` は、YAML やシェルでは空白の後ろにあるときだけコメントになる */
    private fun startsComment(
        line: String,
        index: Int,
    ) = line[index] != '#' || index == 0 || line[index - 1].isWhitespace()

    private fun kindOf(
        word: String,
        isCalled: Boolean,
    ): SyntaxSpan.Kind? =
        when {
            (if (ignoresCase) word.lowercase() else word) in keywords -> SyntaxSpan.Kind.Keyword
            word.startsWith('@') -> SyntaxSpan.Kind.Type
            SyntaxSpan.Kind.Type !in plain && word.first().isUpperCase() -> SyntaxSpan.Kind.Type
            isCalled -> SyntaxSpan.Kind.Function
            else -> null
        }

    /** 文字列の終わり。閉じていなければ、文字列でないことがあるため null を返す */
    private fun endOfString(
        line: String,
        start: Int,
    ): Int? {
        val quote = line[start]
        var index = start + 1
        while (index < line.length) {
            when (line[index]) {
                '\\' -> index += 2
                quote -> return index + 1
                else -> index++
            }
        }
        return null
    }

    /** 隣り合った同じ区分を、1 つにまとめる */
    private fun List<SyntaxSpan>.joined(): List<SyntaxSpan> =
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
        val kind: SyntaxSpan.Kind,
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

internal fun Char.isWordStart() = isLetter() || this == '_' || this == '@'

private fun Char.isWordPart() = isLetterOrDigit() || this == '_'

/** 英文の `it's` のように、単語に続く記号。Python の `f'…'` のように、1 文字の後ろの記号は文字列の始まりである */
private fun String.isApostrophe(index: Int) =
    this[index] == '\'' && index >= 2 && this[index - 1].isLetterOrDigit() && this[index - 2].isLetterOrDigit()

/** 小数点を含めた、数の終わり */
private fun String.endOfNumber(start: Int): Int {
    val end = endOfWord(start)
    val hasFraction = getOrNull(end) == '.' && getOrNull(end + 1)?.isDigit() == true
    return if (hasFraction) endOfWord(end + 1) else end
}

internal fun String.endOfWord(start: Int): Int {
    var end = start + 1
    while (end < length && this[end].isWordPart()) end++
    return end
}
