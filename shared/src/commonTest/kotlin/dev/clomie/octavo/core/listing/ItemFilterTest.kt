package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.pick.ActorChoice
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemFilterTest {
    private val hana = ActorChoice(Actor("hana-k", avatarUrl = null, isPerson = true))
    private val bot = ActorChoice(Actor("review-bot", avatarUrl = null, isPerson = false))

    @Test
    fun findsOpenItemsAtFirst() {
        assertEquals("repo:toga4/octavo is:pr is:open sort:updated-desc", ItemFilter().query(ItemKind.Pull))
        assertEquals("repo:toga4/octavo is:issue is:open sort:updated-desc", ItemFilter().query(ItemKind.Issue))
    }

    /** 開いている PR は、レビューできるものと Draft に分けられる。マージした PR も閉じているため、閉じただけの PR と分ける */
    @Test
    fun separatesStates() {
        val queries = ItemState.entries.associateWith { state -> ItemFilter(state).query(ItemKind.Pull) }

        assertEquals("repo:toga4/octavo is:pr is:open sort:updated-desc", queries[ItemState.Open])
        assertEquals("repo:toga4/octavo is:pr is:open draft:false sort:updated-desc", queries[ItemState.Ready])
        assertEquals("repo:toga4/octavo is:pr is:open draft:true sort:updated-desc", queries[ItemState.Draft])
        assertEquals("repo:toga4/octavo is:pr is:merged sort:updated-desc", queries[ItemState.Merged])
        assertEquals("repo:toga4/octavo is:pr is:closed -is:merged sort:updated-desc", queries[ItemState.Closed])
        assertEquals("repo:toga4/octavo is:pr sort:updated-desc", queries[ItemState.All])
    }

    @Test
    fun joinsConditions() {
        val labels = listOf("good first issue", "a \"b\"").map { Label(it, it, color = null) }
        val filter = ItemFilter(author = bot, assignee = hana, labels = labels, order = Order(ItemOrder.Comments))

        assertEquals(
            "repo:toga4/octavo is:issue is:open author:app/review-bot assignee:hana-k " +
                """label:"good first issue" label:"a \"b\"" sort:comments-desc""",
            filter.query(ItemKind.Issue),
        )
    }

    @Test
    fun sortsInBothDirections() {
        val sorts =
            ItemOrder.entries.filter { it != ItemOrder.Upvotes }.flatMap { basis ->
                Direction.entries.map {
                    ItemFilter(order = Order(basis, it)).query(ItemKind.Pull).substringAfter("sort:")
                }
            }

        assertEquals(
            listOf(
                "updated-desc",
                "updated-asc",
                "created-desc",
                "created-asc",
                "comments-desc",
                "comments-asc",
                "reactions-desc",
                "reactions-asc",
            ),
            sorts,
        )
    }

    /** ほかのリポジトリを探す条件は捨てる。状態と並べ方を書けば、ボタンで選んだものより優先する */
    @Test
    fun acceptsSearchSyntaxInWords() {
        val filter = ItemFilter(words = " 行番号  repo:nagi/web -org:nagi in:title sort:created-asc ")

        assertEquals(
            "repo:toga4/octavo is:pr is:open (行番号  in:title sort:created-asc)",
            filter.query(ItemKind.Pull),
        )
        assertEquals(
            "repo:toga4/octavo is:pr (行番号 is:closed) sort:updated-desc",
            ItemFilter(words = "行番号 is:closed").query(ItemKind.Pull),
        )
    }

    /** Discussion の検索は、種類を絞る条件が要らず、作った順に並べる名前が PR と Issue とは違う */
    @Test
    fun findsDiscussions() {
        val questions = DiscussionCategory("qa", "Q&A", "🙏", isAnswerable = true)
        val queries =
            listOf(
                ItemFilter(),
                ItemFilter(ItemState.Unanswered, category = questions),
                ItemFilter(ItemState.Answered, order = Order(ItemOrder.Created)),
                ItemFilter(ItemState.Closed, order = Order(ItemOrder.Created, Direction.Ascending)),
                ItemFilter(ItemState.All, order = Order(ItemOrder.Upvotes)),
                ItemFilter(words = "is:unanswered"),
                ItemFilter(words = "幅 sort:created-asc in:title"),
            ).map { it.query(ItemKind.Discussion) }

        assertEquals(
            listOf(
                "repo:toga4/octavo is:open sort:updated-desc",
                """repo:toga4/octavo is:open is:unanswered category:"Q&A" sort:updated-desc""",
                "repo:toga4/octavo is:answered sort:date_created-desc",
                "repo:toga4/octavo is:closed -is:merged sort:date_created-asc",
                "repo:toga4/octavo sort:top-desc",
                "repo:toga4/octavo (is:unanswered) sort:updated-desc",
                "repo:toga4/octavo is:open (幅 sort:date_created-asc in:title)",
            ),
            queries,
        )
    }

    @Test
    fun togglesLabel() {
        val (bug, wish) = listOf("不具合", "要望").map { Label(it, it, color = null) }

        val both = ItemFilter().toggle(bug).toggle(wish)

        assertEquals(listOf(bug, wish), both.labels)
        assertEquals(listOf(wish), both.toggle(bug).labels)
    }

    private fun ItemFilter.query(kind: ItemKind) = toQuery(RepositoryRef("toga4", "octavo"), kind)
}
