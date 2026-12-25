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
                        """{"requestedReviewer":{"__typename":"Team","combinedSlug":"nagi/core","teamAvatarUrl":"team.png"}}""",
                        """{"requestedReviewer":null}""",
                    ),
                latestReviews = null,
            )

        assertEquals(listOf(Actor("nagi/core", avatarUrl = "team.png", isPerson = false)), reviewers.map { it.actor })
    }

    /** 頼み直したことを取り消すと、前のレビューの結果に戻る */
    @Test
    fun returnsToLastReviewWhenCanceled() {
        val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
        val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
        val reviewed = listOf(Reviewer(hana, Reviewer.State.Approved))

        val requested = reviewed.request(hana).request(ren)

        assertEquals(listOf(Reviewer.State.Pending, Reviewer.State.Pending), requested.map { it.state })
        assertEquals(listOf(true, true), requested.map { it.isRequested })
        assertEquals(reviewed, requested.cancel(hana).cancel(ren))
    }

    /** 取り消されたレビューは、待っている状態に見せるが、頼まれてはいない */
    @Test
    fun readsDismissedReview() {
        val reviewer =
            Reviewer
                .of(
                    requests = null,
                    latestReviews = nodes("""{"state":"DISMISSED","author":{"__typename":"User","login":"hana-k"}}"""),
                ).single()

        assertEquals(Reviewer.State.Pending to false, reviewer.state to reviewer.isRequested)
    }

    private inline fun <reified T> nodes(vararg nodes: String): Nodes<T> =
        GitHubJson.decodeFromString("""{"pageInfo":{"hasNextPage":false},"nodes":[${nodes.joinToString()}]}""")
}
