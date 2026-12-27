package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 検索で見つけたもの */
class Found<T>(
    val items: List<T>,
    /** 組織がこのアプリを認めていないときなど、読めないものがあったときの、GitHub の説明 */
    val error: String?,
)

/** 検索の [query] に合う PR か Issue をすべて探し、[fields] の項目を、更新が新しい順に読む */
suspend inline fun <reified T> GitHubClient.search(
    query: String,
    fields: String,
): Found<T> = readAll { after -> searchPage("$query archived:false sort:updated-desc", fields, after) }

@PublishedApi
internal suspend fun <T> readAll(load: suspend (after: String?) -> FoundPage<T>): Found<T> {
    val first = load(null)
    var error = first.error
    val items =
        first.nodes.all { after ->
            val next = load(after)
            error = error ?: next.error
            next.nodes
        }
    return Found(items, error)
}

/** 検索で見つけたものの 1 ページ */
class FoundPage<T>(
    val nodes: Nodes<T>,
    /** 条件に合う数。GitHub は、そのうちの [SEARCH_LIMIT] 件までを返す */
    val total: Int,
    /** 読めないものがあったときの、GitHub の説明 */
    val error: String?,
) {
    fun <R> map(transform: (T) -> R) = FoundPage(nodes.map(transform), total, error)
}

/** GitHub が検索で返す数の上限 */
const val SEARCH_LIMIT = 1000

/** 検索で探すもの */
enum class SearchTarget(
    @PublishedApi internal val type: String,
    @PublishedApi internal val count: String,
) {
    /** PR と Issue */
    Items("ISSUE", "issueCount"),

    /** PR と Issue。[Items] と違い、`AND`・`OR`・括弧を使える */
    ItemsByLogic("ISSUE_ADVANCED", "issueCount"),
    Repositories("REPOSITORY", "repositoryCount"),

    /** 利用者と organization */
    People("USER", "userCount"),
}

/** 検索の [query] に合うもののうち、[after] の次の 50 件の、[fields] の項目を読む */
suspend inline fun <reified T> GitHubClient.searchPage(
    query: String,
    fields: String,
    after: String?,
    target: SearchTarget = SearchTarget.Items,
): FoundPage<T> {
    val response =
        graphql<SearchData<T>>(searchQuery(fields, target)) {
            put("query", query)
            put("after", after)
        }
    return response.readable.search.toPage(response.error)
}

@PublishedApi
internal fun searchQuery(
    fields: String,
    target: SearchTarget,
): String =
    """
    query(${'$'}query: String!, ${'$'}after: String) {
      search(query: ${'$'}query, type: ${target.type}, first: 50, after: ${'$'}after) {
        total: ${target.count}
        ${Nodes.PAGE_INFO}
        nodes { $fields }
      }
    }
    """

@PublishedApi
@Serializable
internal class SearchData<T>(
    val search: SearchNode<T>,
)

@PublishedApi
@Serializable
internal class SearchNode<T>(
    private val total: Int,
    private val nodes: List<T?>,
    private val pageInfo: PageInfo,
) {
    fun toPage(error: String?) = FoundPage(Nodes(nodes, pageInfo), total, error)
}

/** 引用符で囲んだ言葉。中の `\"` と `\\` は、探す文字である */
val QuotedWords = Regex(""""(?:\\.|[^"\\])*"""")

/** 検索の言葉から、探す場所の条件を除く。1 つのリポジトリの中を探すときに残すと、ほかのリポジトリのものが混ざる */
fun String.withoutPlaces(): String = replace(QuotedOrPlace) { if (it.value.startsWith('"')) it.value else " " }.trim()

/** 引用符の中の `repo:` は探す文字で、条件ではない */
private val QuotedOrPlace = Regex("""${QuotedWords.pattern}|(?<!\S)-?(?:repo|org|user):\S+""")

/**
 * 利用者が書いた検索の言葉を、前に付ける条件と組み合わせられるように、括弧で囲む。
 *
 * 囲まないと、`OR` の後ろが条件の外になり、ほかのリポジトリのものまで見つかる。
 */
fun String.toSearchGroup(): String {
    val words = if (count { it == '"' } % 2 == 0) this else replace('"', ' ')
    val plain = words.plainBrackets()
    return "(${words.mapIndexed { index, char -> if (index in plain) ' ' else char }.joinToString("")})"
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

/** GraphQL のリポジトリ。問い合わせには [FIELDS] を使う */
@Serializable
class RepositoryNode(
    val name: String,
    val owner: ActorNode,
) {
    fun toRef() = RepositoryRef(owner.toActor().name, name)

    companion object {
        const val FIELDS_OF_REPOSITORY = "name owner { ${ActorNode.FIELDS} }"

        /** PR と Issue から、それを含むリポジトリを読む */
        const val FIELDS = "repository { $FIELDS_OF_REPOSITORY }"
    }
}
