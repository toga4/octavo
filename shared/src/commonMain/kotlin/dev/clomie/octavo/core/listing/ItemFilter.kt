package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.query.Qualifier
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.SearchTerm
import dev.clomie.octavo.core.query.quoted
import dev.clomie.octavo.core.query.toSearchGroup
import dev.clomie.octavo.core.query.toSearchTerms
import dev.clomie.octavo.core.query.withoutPlaces

/** リポジトリの中の一覧の種類 */
enum class ItemKind(
    internal val qualifier: String,
    internal val target: QueryTarget,
) {
    Pull("is:pr", QueryTarget.Pulls),
    Issue("is:issue", QueryTarget.Issues),
}

/** リポジトリの PR か Issue を絞る条件 */
data class ItemFilter(
    val state: ItemState = ItemState.Open,
    /** 題名と本文にある言葉。GitHub の検索の書き方も使える */
    val words: String = "",
    val author: ActorChoice? = null,
    val assignee: ActorChoice? = null,
    /** すべてが付いたものだけを見せる */
    val labels: List<Label> = emptyList(),
    val order: ItemOrder = ItemOrder.Updated,
) {
    /** [label] を選ぶか、外す */
    fun toggle(label: Label): ItemFilter {
        val rest = labels.filterNot { it.id == label.id }
        return copy(labels = if (rest.size < labels.size) rest else labels + label)
    }

    /** [repository] の [kind] を探す、GitHub の検索の文 */
    internal fun toQuery(
        repository: RepositoryRef,
        kind: ItemKind,
    ): String {
        // 番号だけの行を並べるため、ほかのリポジトリのものを混ぜない
        val own = words.withoutPlaces()
        val written = own.toSearchTerms().filterNot { it.isUnfinished }
        val conditions =
            listOfNotNull(
                "repo:$repository",
                kind.qualifier,
                // 利用者が状態と並べ方を書いていれば、ボタンで選んだものより優先する
                state.qualifiers.takeUnless { written.any(::isState) },
                author?.let { "author:${it.term}" },
                assignee?.let { "assignee:${it.term}" },
            )
        val names = labels.map { "label:${it.name.quoted()}" }
        val sort = "sort:${order.key}".takeIf { written.none { term -> term.qualifier == Qualifier.Sort } }
        return (conditions + names + own.toSearchGroup() + sort.orEmpty()).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun isState(term: SearchTerm) =
        when (term.qualifier) {
            Qualifier.State, Qualifier.Draft -> true
            Qualifier.Is -> term.value.lowercase() in setOf("open", "closed", "merged", "unmerged", "draft")
            else -> false
        }
}

/** GitHub は、bot を App の名前で探す */
private val ActorChoice.term get() = if (actor.isPerson) actor.name else "app/${actor.name}"

/** 絞り込みで選ぶ状態 */
enum class ItemState(
    internal val qualifiers: String,
) {
    /** Draft の PR を含む */
    Open("is:open"),
    Draft("is:open draft:true"),
    Merged("is:merged"),

    /** マージせずに閉じた PR か、閉じた Issue */
    Closed("is:closed -is:merged"),
    All(""),
}

/** 並べる順 */
enum class ItemOrder(
    internal val key: String,
    internal val label: String,
) {
    Updated("updated-desc", "Recently updated"),
    Newest("created-desc", "Newest"),
    Oldest("created-asc", "Oldest"),
    Comments("comments-desc", "Most commented"),
    Reactions("reactions-desc", "Most reactions"),
}
