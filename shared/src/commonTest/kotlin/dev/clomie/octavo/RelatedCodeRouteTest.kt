package dev.clomie.octavo

import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.timeline.RelatedCommit
import dev.clomie.octavo.core.timeline.RelatedPush
import kotlin.test.Test
import kotlin.test.assertEquals

class RelatedCodeRouteTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val pull = PullRequestRef("toga4", "octavo", 42)

    /** base への force push では、PR が変えていないファイルも見せる */
    @Test
    fun comparesBothSidesOfPush() {
        assertEquals(
            Route.Comparison(octavo, "old", "new", isDirect = true, pull),
            RelatedPush("old", "new", isBase = false).routeFrom(pull),
        )
        assertEquals(
            Route.Comparison(octavo, "old", "new", isDirect = true),
            RelatedPush("old", "new", isBase = true).routeFrom(pull),
        )
    }

    /** PR に入っているコミットは、PR の中の画面で開く */
    @Test
    fun opensCommit() {
        assertEquals(
            Route.Pull(pull, DiffPlace(commit = "abc1234")),
            RelatedCommit("abc1234", repository = null).routeFrom(pull),
        )
        assertEquals(Route.RepositoryCommit(octavo, "abc1234"), RelatedCommit("abc1234", octavo).routeFrom(pull))
        assertEquals(
            Route.RepositoryCommit(octavo, "abc1234"),
            RelatedCommit("abc1234", octavo).routeFrom(IssueRef("toga4", "octavo", 7)),
        )
    }
}
