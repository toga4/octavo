package dev.clomie.octavo.core.query

/** 引用符で囲んだ言葉。中の `\"` と `\\` は、探す文字である */
val QuotedWords = Regex(""""(?:\\.|[^"\\])*"""")

/** 書いたとおりに探せるように、引用符で囲む */
fun String.quoted(): String = "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""

/** 検索の言葉から、探す場所の条件を除く。1 つのリポジトリの中を探すときに残すと、ほかのリポジトリのものが混ざる */
fun String.withoutPlaces(): String = withoutTerms { it.qualifier in Qualifier.Places }.trim()

/** 書きかけの条件を除く。`author:` のような値の無い条件を送ると、GitHub は何も見つけないか、関係の無いものを返す */
fun String.withoutUnfinished(): String = withoutTerms { it.isUnfinished }

/**
 * 利用者が書いた検索の言葉を、前に付ける条件と組み合わせられるように、括弧で囲む。
 *
 * 囲まないと、`OR` の後ろが条件の外になり、ほかのリポジトリのものまで見つかる。
 * 言葉が無ければ空にする。空の括弧があると、GitHub は何も見つけない。
 */
fun String.toSearchGroup(): String {
    val finished = withoutUnfinished()
    val words = if (finished.count { it == '"' } % 2 == 0) finished else finished.replace('"', ' ')
    val plain = words.plainBrackets()
    val group = words.mapIndexed { index, char -> if (index in plain) ' ' else char }.joinToString("")
    return if (group.isBlank()) "" else "(${group.trim()})"
}

/**
 * 条件をまとめる括弧ではないものの位置。
 *
 * 釣り合わない括弧があると、GitHub は何も見つけないか、[toSearchGroup] で囲んだ外まで探す。
 * `main()` のような空の括弧と、`main(a)` のように言葉に付いた括弧でも、何も見つけない。引用符の中は、そのまま探す。
 */
private fun String.plainBrackets(): Set<Int> {
    val plain = mutableSetOf<Int>()
    val opened = ArrayDeque<Int>()
    var isQuoted = false
    forEachIndexed { index, char ->
        if (char == '"') isQuoted = !isQuoted
        if (isQuoted) return@forEachIndexed
        if (char == '(') opened.addLast(index)
        if (char == ')') {
            val start = opened.removeLastOrNull()
            if (start == null || !isGroup(start, index, plain)) plain += listOfNotNull(start, index)
        }
    }
    return plain + opened
}

/** [start] と [end] の括弧が、言葉から離れていて、[plain] を除いた中身がある */
private fun String.isGroup(
    start: Int,
    end: Int,
    plain: Set<Int>,
): Boolean {
    val isApart =
        getOrNull(start - 1).let { it == null || it.isWhitespace() || it == '(' } &&
            getOrNull(end + 1).let { it == null || it.isWhitespace() || it == ')' }
    return isApart && (start + 1..<end).any { !this[it].isWhitespace() && it !in plain }
}
