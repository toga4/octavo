package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.discussion.DiscussionCategory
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
    /** 種類を絞る条件。Discussion は PR と Issue とは別に探すため、要らない */
    internal val qualifier: String,
    internal val target: QueryTarget,
) {
    Pull("is:pr", QueryTarget.Pulls),
    Issue("is:issue", QueryTarget.Issues),
    Discussion("", QueryTarget.Discussions),
}

/** リポジトリの PR・Issue・Discussion を絞る条件 */
data class ItemFilter(
    val state: ItemState = ItemState.Open,
    /** 題名と本文にある言葉。GitHub の検索の書き方も使える */
    val words: String = "",
    val author: ActorChoice? = null,
    val assignee: ActorChoice? = null,
    /** すべてが付いたものだけを見せる */
    val labels: List<Label> = emptyList(),
    val order: Order<ItemOrder> = Order(ItemOrder.Updated),
    /** Discussion だけにある。条件に 2 つ書くと、GitHub はどちらかに入っているものを返す */
    val category: DiscussionCategory? = null,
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
        val own = words.withoutPlaces().let { if (kind == ItemKind.Discussion) it.withDateCreated() else it }
        val written = own.toSearchTerms().filterNot { it.isUnfinished }
        val conditions =
            listOfNotNull(
                "repo:$repository",
                kind.qualifier,
                // 利用者が状態と並べ方を書いていれば、ボタンで選んだものより優先する
                state.qualifiers.takeUnless { written.any(::isState) },
                author?.let { "author:${it.term}" },
                assignee?.let { "assignee:${it.term}" },
                category?.let { "category:${it.name.quoted()}" },
            )
        val names = labels.map { "label:${it.name.quoted()}" }
        val sort =
            "sort:${order.basis.keyIn(kind)}-${order.direction.key}"
                .takeIf { written.none { term -> term.qualifier == Qualifier.Sort } }
        return (conditions + names + own.toSearchGroup() + sort.orEmpty()).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun isState(term: SearchTerm) =
        when (term.qualifier) {
            Qualifier.State, Qualifier.Draft -> true
            Qualifier.Is -> term.value.lowercase() in StateWords
            else -> false
        }
}

/** 欄に書いた `sort:created-desc` も、Discussion の検索が受け付ける名前に直す。そのまま送ると、別の順に並ぶ */
private fun String.withDateCreated(): String =
    toSearchTerms()
        .filter { it.qualifier == Qualifier.Sort && it.value.startsWith("created", ignoreCase = true) }
        .foldRight(this) { term, rest -> rest.replaceRange(term.range, "sort:date_${term.value}") }

private val StateWords = setOf("open", "closed", "merged", "unmerged", "draft", "answered", "unanswered")

/** GitHub は、bot を App の名前で探す */
private val ActorChoice.term get() = if (actor.isPerson) actor.name else "app/${actor.name}"

/** 絞り込みで選ぶ状態 */
enum class ItemState(
    internal val qualifiers: String,
) {
    /** Draft の PR を含む */
    Open("is:open"),

    /** レビューできる、Draft ではない PR */
    Ready("is:open draft:false"),
    Draft("is:open draft:true"),
    Merged("is:merged"),

    /** 答えを選べるカテゴリの、答えが無い Discussion */
    Unanswered("is:open is:unanswered"),

    /** 答えがあれば閉じることが多いため、閉じた Discussion も含む */
    Answered("is:answered"),

    /** マージせずに閉じた PR か、閉じた Issue と Discussion */
    Closed("is:closed -is:merged"),
    All(""),
}

/** PR・Issue・Discussion を並べる基準 */
enum class ItemOrder(
    private val key: String,
    override val label: String,
    override val isTime: Boolean = false,
) : OrderBasis {
    Updated("updated", "Updated", isTime = true),
    Created("created", "Created", isTime = true),
    Comments("comments", "Comments"),
    Reactions("reactions", "Reactions"),

    /** 賛成の数。Discussion だけにある */
    Upvotes("top", "Upvotes"),
    ;

    /** Discussion の検索は、`created` を受け付けず、代わりに `date_created` で並べる */
    internal fun keyIn(kind: ItemKind): String =
        if (kind == ItemKind.Discussion && this == Created) "date_created" else key
}
