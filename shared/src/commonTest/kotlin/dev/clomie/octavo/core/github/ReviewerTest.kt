package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewerTest {
    @Test
    fun showsReviewAgainRequestAsPending() {
        val reviewers =
            Reviewer.of(
                requests = nodes("""{"requestedReviewer":{"__typename":"User","login":"hana-k"}}"""),
                latestReviews =
                    nodes(
                        """{"state":"APPROVED","author":{"__typename":"User","login":"hana-k"}}""",
                        """{"state":"CHANGES_REQUESTED","author":{"__typename":"User","login":"ren-m"}}""",
                    ),
            )

        assertEquals(
            listOf("hana-k" to Reviewer.State.Pending, "ren-m" to Reviewer.State.ChangesRequested),
            reviewers.map { it.actor.name to it.state },
        )
    }

    @Test
    fun readsTeamsAndUnreadableReviewers() {
        val reviewers =
            Reviewer.of(
                requests =
                    nodes(
                        """{"requestedReviewer":{"__typename":"Team","name":"core"}}""",
                        """{"requestedReviewer":null}""",
                    ),
                latestReviews = null,
            )

        assertEquals(listOf(Actor("core", avatarUrl = null, isPerson = false)), reviewers.map { it.actor })
    }

    private inline fun <reified T> nodes(vararg nodes: String): Nodes<T> =
        GitHubJson.decodeFromString("""{"pageInfo":{"hasNextPage":false},"nodes":[${nodes.joinToString()}]}""")
}
