package dev.clomie.octavo.core.listing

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

    /** マージした PR も閉じているため、閉じただけの PR と分ける */
    @Test
    fun separatesStates() {
        val queries = ItemState.entries.associateWith { state -> ItemFilter(state).query(ItemKind.Pull) }

        assertEquals("repo:toga4/octavo is:pr is:open draft:true sort:updated-desc", queries[ItemState.Draft])
        assertEquals("repo:toga4/octavo is:pr is:merged sort:updated-desc", queries[ItemState.Merged])
        assertEquals("repo:toga4/octavo is:pr is:closed -is:merged sort:updated-desc", queries[ItemState.Closed])
        assertEquals("repo:toga4/octavo is:pr sort:updated-desc", queries[ItemState.All])
    }

    @Test
    fun joinsConditions() {
        val labels = listOf("good first issue", "a \"b\"").map { Label(it, it, color = null) }
        val filter = ItemFilter(author = bot, assignee = hana, labels = labels, order = ItemOrder.Comments)

        assertEquals(
            "repo:toga4/octavo is:issue is:open author:app/review-bot assignee:hana-k " +
                """label:"good first issue" label:"a \"b\"" sort:comments-desc""",
            filter.query(ItemKind.Issue),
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

    @Test
    fun togglesLabel() {
        val (bug, wish) = listOf("不具合", "要望").map { Label(it, it, color = null) }

        val both = ItemFilter().toggle(bug).toggle(wish)

        assertEquals(listOf(bug, wish), both.labels)
        assertEquals(listOf(wish), both.toggle(bug).labels)
    }

    private fun ItemFilter.query(kind: ItemKind) = toQuery(RepositoryRef("toga4", "octavo"), kind)
}
