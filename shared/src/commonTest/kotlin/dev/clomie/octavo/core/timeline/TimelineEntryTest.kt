package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.anchor.AnchorTarget
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.settings.ActivityOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TimelineEntryTest {
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)

    @Test
    fun putsPostsBetweenActivities() {
        val activities = listOf(happened("a", 1), happened("b", 3))

        assertEquals(listOf("new", "b", "middle", "a", "old"), idsOf(activities, "middle" to 2, "new" to 4, "old" to 0))
    }

    @Test
    fun keepsOrderOfPostsAtSameTime() =
        assertEquals(listOf("b", "a", "locked"), idsOf(listOf(happened("locked", 1)), "b" to 1, "a" to 1))

    /** 前に書いたコミットを後から push しても、GitHub が返した順を保つ */
    @Test
    fun keepsOrderOfCommitsWrittenBefore() {
        val activities = listOf(happened("a", 10), happened("commit", 1, ActivityKind.Commit), happened("b", 11))

        assertEquals(listOf("b", "commit", "a", "x"), idsOf(activities, "x" to 5))
    }

    /** 文を添えた承認は、会話だけを見せる */
    @Test
    fun hidesReviewShownAsTalk() {
        val activities = listOf(happened("review", 1, ActivityKind.Approved), happened("b", 2, ActivityKind.Approved))

        assertEquals(listOf("b", "review"), idsOf(activities, "review" to 1))
    }

    @Test
    fun joinsSameOperationsInRow() {
        val joined =
            activitiesOf(
                labeled("a", 0, ActivityKind.Labeled),
                labeled("b", 1, ActivityKind.Unlabeled),
                labeled("c", 2, ActivityKind.Labeled),
            ).single()

        assertEquals("a", joined.id)
        assertEquals(setOf("a", "b", "c"), joined.names)
        assertEquals(at(2), joined.at)
        assertEquals(
            listOf(ActivityKind.Labeled to listOf("a", "c"), ActivityKind.Unlabeled to listOf("b")),
            joined.changes.map { change -> change.kind to change.labels.map { it.name } },
        )
    }

    @Test
    fun keepsDifferentOperationsApart() {
        val first = labeled("a", 0, ActivityKind.Labeled)

        listOf(
            "別の人" to labeled("b", 1, ActivityKind.Labeled).copy(actor = ren),
            "別の種類" to happened("b", 1, ActivityKind.Assigned),
            "間を空けた操作" to labeled("b", 60, ActivityKind.Labeled),
        ).forEach { (reason, next) -> assertEquals(2, activitiesOf(first, next).size, reason) }
        // まとめる種類でなければ、同じ種類が続いても分ける
        assertEquals(2, activitiesOf(happened("a", 0), happened("b", 1)).size)
        // 間に文があれば、文の前後が分かるように分ける
        assertEquals(listOf("b", "x", "a"), idsOf(listOf(first, labeled("b", 2, ActivityKind.Labeled)), "x" to 1))
    }

    /** 出来事は ID かコミットで、文は URL の終わりで見分ける。読めなかった説明の行も数える */
    @Test
    fun findsTargetOfLink() {
        val sha = "0123abc4567"
        val activities = listOf(happened("a", 1), happened("b", 2).let { it.copy(names = it.names + sha) })
        val posts =
            listOf(post("c", 3, "issuecomment-1"), post("d", 4, "discussion_r2", review = "pullrequestreview-3"))
        val entries = timelineOf(activities, posts.asReversed(), { it.id }, { it.createdAt })
        val rows = TimelineRows(entries, error = "読めない", idOf = Post::id)

        mapOf(
            "a" to AnchorTarget(1, "a"),
            "event-9" to null,
            "ref-commit-0123abc" to AnchorTarget(2, "b"),
            "issuecomment-1" to AnchorTarget(3, "c"),
            "discussion_r2" to AnchorTarget(4, "d"),
            "pullrequestreview-3" to AnchorTarget(4, "d"),
            "issuecomment-4" to null,
        ).forEach { (name, target) ->
            assertEquals(target, rows.targetOf(ItemAnchor(name)) { listOf(it) }, name)
        }
    }

    private fun post(
        id: String,
        minutes: Int,
        anchor: String,
        review: String? = null,
    ) = Post(
        hana,
        at(minutes),
        emptyList(),
        Reactions(id, emptyList(), canReact = false),
        anchor = anchor,
        review = review,
    )

    private fun activitiesOf(vararg activities: Activity) =
        timelineOf<Nothing>(activities.toList(), emptyList(), { "" }, { at(0) })
            .joined()
            .map { (it as TimelineEntry.Happened).activity }

    /** 新しい順に並べた ID */
    private fun idsOf(
        activities: List<Activity>,
        vararg posts: Pair<String, Int>,
    ) = timelineOf(activities, posts.toList(), { it.first }, { at(it.second) })
        .joined()
        .arranged(ActivityOrder.NewestFirst)
        .map {
            when (it) {
                is TimelineEntry.Happened -> it.activity.id
                is TimelineEntry.Said -> it.post.first
            }
        }

    private fun labeled(
        name: String,
        minutes: Int,
        kind: ActivityKind,
    ) = Activity(name, at(minutes), hana, listOf(Change(kind, labels = listOf(Label(name, name, color = null)))))

    private fun happened(
        id: String,
        minutes: Int,
        kind: ActivityKind = ActivityKind.Locked,
    ) = Activity(id, at(minutes), hana, listOf(Change(kind)))

    private fun at(minutes: Int) = Instant.fromEpochSeconds(minutes * 60L)
}
