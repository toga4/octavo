package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewerTest {
    @Test
    fun showsReviewAgainRequestAsPending() {
        val reviewers =
            Reviewer.of(
                requests = nodes("""{"requestedReviewer":{"__typename":"User","login":"hana-k"}}"""),
                opinionated =
                    nodes(
                        review("APPROVED", "hana-k"),
                        review("CHANGES_REQUESTED", "ren-m"),
                    ),
                latest = null,
                author,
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
                opinionated = null,
                latest = null,
                author,
            )

        assertEquals(listOf(Actor("nagi/core", avatarUrl = "team.png", isPerson = false)), reviewers.map { it.actor })
    }

    /** 承認した後のコメントで、承認を隠さない。作者が会話に返事をしただけのものは並べない */
    @Test
    fun showsCommentWithoutHidingApproval() {
        val reviewers =
            Reviewer.of(
                requests = nodes("""{"requestedReviewer":{"__typename":"User","login":"sora"}}"""),
                opinionated = nodes(review("APPROVED", "hana-k"), review("DISMISSED", "aoi-s")),
                latest =
                    nodes(
                        review("COMMENTED", "ren-m"),
                        review("COMMENTED", "hana-k"),
                        review("COMMENTED", "aoi-s"),
                        review("COMMENTED", "sora"),
                        review("COMMENTED", "toga4"),
                    ),
                author,
            )

        assertEquals(
            listOf(
                "sora" to Reviewer.State.Pending,
                "hana-k" to Reviewer.State.Approved,
                "ren-m" to Reviewer.State.Commented,
                "aoi-s" to Reviewer.State.Commented,
            ),
            reviewers.map { it.actor.name to it.state },
        )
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
                    opinionated = nodes(review("DISMISSED", "hana-k")),
                    latest = null,
                    author,
                ).single()

        assertEquals(Reviewer.State.Pending to false, reviewer.state to reviewer.isRequested)
    }

    private val author = Actor("toga4", avatarUrl = null, isPerson = true)

    private fun review(
        state: String,
        login: String,
    ) = """{"state":"$state","author":{"__typename":"User","login":"$login"}}"""

    private inline fun <reified T> nodes(vararg nodes: String): Nodes<T> =
        GitHubJson.decodeFromString("""{"pageInfo":{"hasNextPage":false},"nodes":[${nodes.joinToString()}]}""")
}
