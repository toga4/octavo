package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class PickedCommitsTest {
    /** 新しい順。c4 がいちばん新しい */
    private val all =
        listOf("c4", "c3", "c2", "c1").map {
            Commit("${it}aaaa", "$it の題名", Actor.Ghost, Instant.parse("2026-01-01T00:00:00Z"), 0, 0)
        }
    private val pull = PullRequestRef("toga4", "octavo", 42)

    /** GitHub の Web と同じく、古いコミットを 1 と数える */
    @Test
    fun movesToNeighbors() {
        val oldest = PickedCommits(all, CommitRange("c1aaaa"))
        assertEquals("1/4", oldest.place)
        assertEquals(null, oldest.older)
        assertEquals(CommitRange("c2aaaa"), oldest.newer)

        val newest = PickedCommits(all, CommitRange("c4aaaa"))
        assertEquals("4/4", newest.place)
        assertEquals(CommitRange("c3aaaa"), newest.older)
        assertEquals(null, newest.newer)
    }

    /** どちらの端を先に選んでも、同じ範囲になる */
    @Test
    fun picksRange() {
        val commits = PickedCommits(all, range = null)
        val range = CommitRange("c3aaaa", "c2aaaa", previous = "c1aaaa")
        assertEquals(range, commits.rangeOf(all[1], all[2]))
        assertEquals(range, commits.rangeOf(all[2], all[1]))

        val picked = PickedCommits(all, range)
        assertEquals(listOf("c3aaaa", "c2aaaa"), picked.picked.map { it.sha })
        assertEquals("2–3/4", picked.place)
        assertEquals("https://github.com/toga4/octavo/pull/42/files/c1aaaa..c3aaaa", range.subjectIn(pull).url)
    }

    @Test
    fun picksRangeFromFirstCommit() {
        val range = PickedCommits(all, range = null).rangeOf(all[0], all[3])

        assertEquals(CommitRange("c4aaaa", "c1aaaa", previous = null), range)
        assertEquals("https://github.com/toga4/octavo/pull/42/files/c4aaaa", range.subjectIn(pull).url)
    }

    /** 同じコミットを 2 回選ぶと、1 つのコミットの差分になる */
    @Test
    fun picksOneCommitTwice() {
        val range = PickedCommits(all, range = null).rangeOf(all[1], all[1])

        assertEquals(DiffSubject.Commit(pull.repository, "c3aaaa", pull), range.subjectIn(pull))
    }

    /** GitHub の Web と同じく、前回のレビューのコミットと先端のコミットを比べる */
    @Test
    fun picksChangesSinceReview() {
        val since = checkNotNull(PickedCommits(all, range = null, reviewed = "c2aaaa").sinceReview)
        val range = checkNotNull(since.range)
        assertEquals(2, since.commits)
        assertEquals("https://github.com/toga4/octavo/pull/42/files/c2aaaa..c4aaaa", range.subjectIn(pull).url)

        val picked = PickedCommits(all, range, reviewed = "c2aaaa")
        assertTrue(picked.isSinceReview)
        assertEquals(listOf("c4aaaa", "c3aaaa"), picked.picked.map { it.sha })
    }

    /** base を取り込んだだけのコミットは、1 つのコミットとして見せると、base の変更をすべて含む */
    @Test
    fun comparesEvenOneCommitSinceReview() {
        val since = checkNotNull(PickedCommits(all, range = null, reviewed = "c3aaaa").sinceReview)
        val range = CommitRange("c4aaaa", previous = "c3aaaa")

        assertEquals(1, since.commits)
        assertEquals(range, since.range)
        assertEquals(DiffSubject.Range(pull, range), range.subjectIn(pull))
        assertEquals(null, PickedCommits(all, range).older)
    }

    /** rebase や force push で PR から外れたコミットとも比べる */
    @Test
    fun comparesWithReplacedCommit() {
        val since = checkNotNull(PickedCommits(all, range = null, reviewed = "gone").sinceReview)

        assertEquals(4, since.commits)
        assertEquals(CommitRange("c4aaaa", "c1aaaa", previous = "gone"), since.range)
    }

    @Test
    fun hasNothingNewAfterReviewingLatest() {
        val commits = PickedCommits(all, range = null, reviewed = "c4aaaa")

        assertEquals(0, commits.sinceReview?.commits)
        assertEquals(null, commits.sinceReview?.range)
        // すべての変更を見ているときと、見分ける
        assertFalse(commits.isSinceReview)
        assertEquals(null, PickedCommits(all, range = null).sinceReview)
        assertEquals(null, PickedCommits(all = null, range = null, reviewed = "c4aaaa").sinceReview)
    }

    /** リンクの短い番号でも見つける。force push で PR から外れたコミットは、位置を見せない */
    @Test
    fun findsShortNumber() {
        assertEquals("3/4", PickedCommits(all, CommitRange("c3aa")).place)
        assertEquals(null, PickedCommits(all, CommitRange("gone")).place)
        assertEquals(null, PickedCommits(all = null, CommitRange("c3aa")).place)
    }
}
