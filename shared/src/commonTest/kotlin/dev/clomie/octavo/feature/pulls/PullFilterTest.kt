package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class PullFilterTest {
    private val nagi = PullScope("nagi")
    private val api = PullScope("nagi", "api")
    private val web = PullScope("nagi", "web")
    private val octavo = PullScope("toga4", "octavo")
    private val repos = listOf("api", "web")

    @Test
    fun showsEverythingWhenNothingIsPicked() {
        assertTrue(PullFilter().shows(PullRequestRef("nagi", "api", 1)))
    }

    /** organization を選ぶと、選んだ後に増えたリポジトリも見せる */
    @Test
    fun showsEveryRepositoryOfOwner() {
        val filter = PullFilter(listOf(octavo)).toggle(nagi, repos)

        assertTrue(filter.shows(PullRequestRef("nagi", "new", 1)))
        assertTrue(filter.shows(PullRequestRef("toga4", "octavo", 1)))
        assertFalse(filter.shows(PullRequestRef("toga4", "other", 1)))
    }

    @Test
    fun picksSeveralRepositories() {
        val filter = PullFilter().toggle(api, repos).toggle(octavo, listOf("octavo"))

        assertEquals(listOf(api, octavo), filter.scopes)
        assertEquals(listOf(octavo), filter.toggle(api, repos).scopes)
    }

    @Test
    fun replacesRepositoriesWithOwner() {
        assertEquals(listOf(octavo, nagi), PullFilter(listOf(api, octavo)).toggle(nagi, repos).scopes)
    }

    /** organization を選んだまま 1 つを外すと、残りのリポジトリを選んだことになる */
    @Test
    fun excludesOneRepositoryFromOwner() {
        assertEquals(listOf(web, octavo), PullFilter(listOf(nagi, octavo)).toggle(api, repos).scopes)
    }

    /** 選んだまま PR が無くなったリポジトリも、外せるように並べる */
    @Test
    fun listsOwnersOfPullsAndPickedScopes() {
        val lists =
            PullLists(
                mine = listOf(item("toga4", "octavo"), item("nagi", "web")),
                requested = listOf(item("nagi", "api")),
            )

        val owners = lists.owners(PullFilter(listOf(PullScope("nagi", "old"), PullScope("gone"))))

        assertEquals(
            listOf("gone" to emptyList(), "nagi" to listOf("api", "old", "web"), "toga4" to listOf("octavo")),
            owners.map { it.actor.name to it.repos },
        )
    }

    private fun item(
        owner: String,
        repo: String,
    ) = PullItem(
        id = "$owner/$repo",
        ref = PullRequestRef(owner, repo, 1),
        owner = Actor(owner, avatarUrl = null, isPerson = true),
        title = "",
        isDraft = false,
        author = Actor.Ghost,
        reviewers = emptyList(),
        unresolvedThreads = PartialCount(0),
        updatedAt = Instant.fromEpochSeconds(0),
    )
}
