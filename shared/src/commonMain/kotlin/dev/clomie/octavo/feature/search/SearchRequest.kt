package dev.clomie.octavo.feature.search

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ItemKind
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.QuotedWords
import dev.clomie.octavo.core.query.quoted
import dev.clomie.octavo.core.query.toSearchGroup
import dev.clomie.octavo.core.query.toSearchTerms
import dev.clomie.octavo.core.query.withoutPlaces
import dev.clomie.octavo.core.query.withoutUnfinished
import dev.clomie.octavo.core.text.takeWhole

/** 探すものの種類 */
enum class SearchKind(
    internal val label: String,
    internal val target: QueryTarget,
    /** 1 つのリポジトリの中でも探せる */
    internal val isInRepository: Boolean,
) {
    Pulls("PRs", QueryTarget.Pulls, isInRepository = true),
    Issues("Issues", QueryTarget.Issues, isInRepository = true),
    Code("Code", QueryTarget.Code, isInRepository = true),
    Commits("Commits", QueryTarget.Commits, isInRepository = true),
    Repositories("Repositories", QueryTarget.Repositories, isInRepository = false),
    People("People", QueryTarget.People, isInRepository = false),
}

/** 検索の言葉と、探す範囲 */
data class SearchRequest(
    /** 利用者が書いたもの。GitHub の検索の書き方も使える */
    val words: String,
    /** null なら GitHub の全体 */
    val repository: RepositoryRef? = null,
) {
    /** PR か Issue を探す検索の文 */
    fun toQuery(kind: ItemKind): String = inScope(kind.qualifier, ownWords.toSearchGroup())

    fun toCodeQuery(): String = inScope(ownWords.toCodeWords())

    /** コミットの検索では、`author:` などの条件を括弧で囲むと、何も見つからない。`OR` を書いても、リポジトリの外は探さない */
    fun toCommitQuery(): String = inScope(ownWords.withoutUnfinished())

    private val ownWords get() = if (repository == null) words else words.withoutPlaces()

    private fun inScope(vararg conditions: String): String =
        (listOfNotNull(repository?.let { "repo:$it" }) + conditions).filter { it.isNotEmpty() }.joinToString(" ")
}

/**
 * コードを探す言葉から、引用符の外にある記号を取り除く。
 *
 * `main()` や `a,` のように記号を付けたままにすると、GitHub は何も見つけないか、エラーを返す。
 * `language:c++` のような条件と、`a.b`・`List<Item>` のような名前に使うものは残す。引用符の中は、そのまま探せる。
 */
internal fun String.toCodeWords(): String {
    val written = withoutUnfinished()
    val conditions = written.toSearchTerms().filter { QueryTarget.Code in it.qualifier?.targets.orEmpty() }
    val kept = conditions.map { it.range } + QuotedWords.findAll(written).map { it.range }
    return written
        .mapIndexed { index, char -> if (char.isCode() || kept.any { index in it }) char else ' ' }
        .joinToString("")
}

private fun Char.isCode() = isLetterOrDigit() || this in "_-.:/<>@"

/**
 * 選んだコードを、そのまま探す言葉にする。
 *
 * コードの検索は、行をまたいで探せないため、文字のある初めの行だけを使う。
 * 名前だけなら言葉のまま、記号や空白を含むなら、書いたとおりに探せるように引用符で囲む。
 */
fun String.toCodePhrase(): String {
    val line = lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
    if (line.all { it.isLetterOrDigit() || it == '_' }) return line
    // 名前の途中で切っても、GitHub は、その文字を含む所を見つける
    return line.takeWhole(MAX_PHRASE).trimEnd().quoted()
}

/** 引用のために足す `\` で倍の長さになっても、GitHub が受け付ける長さ。1000 文字の言葉は断る */
private const val MAX_PHRASE = 200
