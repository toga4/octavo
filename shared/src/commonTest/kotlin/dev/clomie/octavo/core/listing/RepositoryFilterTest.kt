package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RepositoryFilterTest {
    private val nagi = RepositoryScope("nagi")
    private val api = RepositoryScope("nagi", "api")
    private val web = RepositoryScope("nagi", "web")
    private val octavo = RepositoryScope("toga4", "octavo")
    private val repos = listOf("api", "web")

    @Test
    fun showsEverythingWhenNothingIsPicked() {
        assertTrue(RepositoryFilter().shows(RepositoryRef("nagi", "api")))
    }

    /** organization を選ぶと、選んだ後に増えたリポジトリも見せる */
    @Test
    fun showsEveryRepositoryOfOwner() {
        val filter = RepositoryFilter(listOf(octavo)).toggle(nagi, repos)

        assertTrue(filter.shows(RepositoryRef("nagi", "new")))
        assertTrue(filter.shows(RepositoryRef("toga4", "octavo")))
        assertFalse(filter.shows(RepositoryRef("toga4", "other")))
    }

    @Test
    fun picksSeveralRepositories() {
        val filter = RepositoryFilter().toggle(api, repos).toggle(octavo, listOf("octavo"))

        assertEquals(listOf(api, octavo), filter.scopes)
        assertEquals(listOf(octavo), filter.toggle(api, repos).scopes)
    }

    @Test
    fun replacesRepositoriesWithOwner() {
        assertEquals(listOf(octavo, nagi), RepositoryFilter(listOf(api, octavo)).toggle(nagi, repos).scopes)
    }

    /** organization を選んだまま 1 つを外すと、残りのリポジトリを選んだことになる */
    @Test
    fun excludesOneRepositoryFromOwner() {
        assertEquals(listOf(web, octavo), RepositoryFilter(listOf(nagi, octavo)).toggle(api, repos).scopes)
    }

    /** 選んだまま PR が無くなったリポジトリも、外せるように並べる */
    @Test
    fun listsOwnersOfPullsAndPickedScopes() {
        val items = listOf(item("toga4", "octavo"), item("nagi", "web"), item("nagi", "api"))

        val owners =
            items
                .map { it.place }
                .owners(RepositoryFilter(listOf(RepositoryScope("nagi", "old"), RepositoryScope("gone"))))

        assertEquals(
            listOf("gone" to emptyList(), "nagi" to listOf("api", "old", "web"), "toga4" to listOf("octavo")),
            owners.map { it.actor.name to it.repos },
        )
    }

    /** 選んだまま一覧から無くなった持ち主も、覚えたアイコンで見せる */
    @Test
    fun remembersOwnersOfPickedScopes() {
        val toga4 = Actor("toga4", "https://example.com/toga4.png", isPerson = true)
        val web = Actor("web", "https://example.com/web.png", isPerson = false)

        val filter = RepositoryFilter(listOf(octavo)).withOwners(listOf(toga4, web))

        assertEquals(listOf("toga4"), filter.owners.map { it.name })
        assertEquals(
            toga4,
            emptyList<ListedItem>()
                .map { it.place }
                .owners(filter)
                .single()
                .actor,
        )
        assertEquals(filter, filter.withOwners(emptyList()))
        assertEquals(emptyList(), filter.remove(octavo).withOwners(emptyList()).owners)
    }

    @Test
    fun readsOnlyUnknownOwners() {
        val filter =
            RepositoryFilter(listOf(octavo, api, web)).withOwners(listOf(Actor("toga4", null, isPerson = true)))

        assertEquals(listOf("nagi"), filter.unknownOwners(emptyList()))
        assertEquals(emptyList(), filter.unknownOwners(listOf(Actor("nagi", null, isPerson = false))))
    }

    private fun item(
        owner: String,
        repo: String,
    ) = object : ListedItem {
        override val id = "$owner/$repo"
        override val ref = PullRequestRef(owner, repo, 1)
        override val title = "title"
        override val owner = Actor(owner, avatarUrl = null, isPerson = true)
    }
}
