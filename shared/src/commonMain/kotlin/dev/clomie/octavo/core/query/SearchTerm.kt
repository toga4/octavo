package dev.clomie.octavo.core.query

/** 検索の言葉を、引用符の外にある空白と括弧で区切った 1 つ */
class SearchTerm(
    /** 元の文での位置 */
    val range: IntRange,
    /** GitHub が条件として読む名前。条件でなければ null */
    val qualifier: Qualifier?,
    /** 条件の値か、探す言葉。引用符は付けたまま残す */
    val value: String,
) {
    /** 値をまだ書いていないか、引用符を閉じていない条件 */
    val isUnfinished: Boolean get() = qualifier != null && (value.isEmpty() || OpenQuote.containsMatchIn(value))

    private companion object {
        val OpenQuote = Regex("""^(?:[^"]|"(?:\\.|[^"\\])*")*"(?:\\.|[^"\\])*\\?$""")
    }
}

/** 条件でない `:` を含む言葉 (`std::vector` や `https://…`) は、1 つの言葉として返す */
fun String.toSearchTerms(): List<SearchTerm> =
    Term
        .findAll(this)
        .filter { it.value.isNotEmpty() }
        .map { match ->
            val (key, value) = match.destructured
            val qualifier = Qualifier.of(key)
            SearchTerm(match.range, qualifier, if (qualifier == null) match.value else value)
        }.toList()

/** [isDropped] に合うものを、後ろの空白と一緒に除く */
fun String.withoutTerms(isDropped: (SearchTerm) -> Boolean): String =
    toSearchTerms().filter(isDropped).foldRight(this) { term, rest ->
        rest.substring(0, term.range.first) + rest.substring(term.range.last + 1).trimStart()
    }

/** 閉じていない引用符は、文の終わりまで続くものとして読む */
private val Term = Regex("""-?(?:([A-Za-z][A-Za-z-]*):)?((?:"(?:\\.|[^"\\])*(?:"|\\?$)|[^\s()"])*)""")
