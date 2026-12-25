package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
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
        assertTrue(RepositoryFilter().shows(PullRequestRef("nagi", "api", 1)))
    }

    /** organization を選ぶと、選んだ後に増えたリポジトリも見せる */
    @Test
    fun showsEveryRepositoryOfOwner() {
        val filter = RepositoryFilter(listOf(octavo)).toggle(nagi, repos)

        assertTrue(filter.shows(PullRequestRef("nagi", "new", 1)))
        assertTrue(filter.shows(PullRequestRef("toga4", "octavo", 1)))
        assertFalse(filter.shows(PullRequestRef("toga4", "other", 1)))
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

        val owners = items.owners(RepositoryFilter(listOf(RepositoryScope("nagi", "old"), RepositoryScope("gone"))))

        assertEquals(
            listOf("gone" to emptyList(), "nagi" to listOf("api", "old", "web"), "toga4" to listOf("octavo")),
            owners.map { it.actor.name to it.repos },
        )
    }

    private fun item(
        owner: String,
        repo: String,
    ) = object : ListedItem {
        override val id = "$owner/$repo"
        override val ref = PullRequestRef(owner, repo, 1)
        override val owner = Actor(owner, avatarUrl = null, isPerson = true)
    }
}
