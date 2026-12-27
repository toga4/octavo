package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class LatestApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")

    /** [happenedNode] の日時 */
    private var notifiedAt = Instant.parse("2026-01-02T00:00:00Z")

    @Test
    fun describesWhatHappened() =
        runTest {
            val user = """{"__typename": "User", "login": "ren-m", "avatarUrl": null}"""
            val hana = """{"__typename": "User", "login": "hana-k", "avatarUrl": null}"""
            val expected =
                listOf(
                    written("IssueComment", "直しました。\\n\\n確認を  お願いします。") to "直しました。 確認を お願いします。",
                    written("PullRequestReview", "良さそう", "APPROVED") to "approved 良さそう",
                    written("PullRequestReview", "", "APPROVED") to "approved",
                    written("PullRequestReview", "", "COMMENTED", remark = "ここは?") to "ここは?",
                    happenedNode("ReviewRequestedEvent", fields = """"person": $user""") to
                        "requested review from ren-m",
                    happenedNode(
                        "HeadRefForcePushedEvent",
                        fields = """"beforeCommit": {"oid": "9ab44e1aaaa"}, "afterCommit": {"oid": "7be20d1aaaa"}""",
                    ) to "force-pushed",
                    happenedNode(
                        "PullRequestCommit",
                        fields =
                            """"commit": {"oid": "7be20d1aaaa", "messageHeadline": "測り直す回数を減らす",
                                "committedDate": "2026-01-02T00:00:00Z", "author": {"user": $hana}}""",
                    ) to "committed 測り直す回数を減らす",
                )

            expected.forEach { (node, text) -> assertEquals("hana-k" to text, latest(node)) }
        }

    /** GitHub は、マージと同時に閉じた出来事も返す */
    @Test
    fun prefersMergeToClosing() =
        runTest {
            val merged = happenedNode("MergedEvent", fields = """"value": "main"""")

            assertEquals("hana-k" to "merged main", latest(merged, happenedNode("ClosedEvent")))
        }

    /** 文もコードへのコメントも無いレビューは飛ばし、その前に起きたことを見せる */
    @Test
    fun skipsEmptyReview() =
        runTest {
            val empty = written("PullRequestReview", "", "COMMENTED")

            assertEquals("hana-k" to "コメント", latest(written("IssueComment", "コメント"), empty))
            assertEquals(null, latest(empty))
        }

    /** 通知の後に積んだコミットなどを見せない */
    @Test
    fun ignoresWhatHappenedAfterNotification() =
        runTest {
            val comment = written("IssueComment", "コメント")
            val later = happenedNode("ReopenedEvent").replace("2026-01-02", "2026-01-03")

            assertEquals("hana-k" to "コメント", latest(comment, later))
            notifiedAt = Instant.parse("2026-01-03T00:00:00Z")
            assertEquals("hana-k" to "reopened", latest(comment, later))
        }

    private suspend fun latest(vararg nodes: String): Pair<String?, String>? {
        val reference = MarkdownReference(octavo, 42)
        val api =
            LatestApi(
                fakeGitHub {
                    """{"data": {"repository0": {"item42": {"timelineItems": ${nodes(*nodes)}}}}}"""
                },
            )
        return api.read(mapOf(reference to notifiedAt))[reference]?.let { it.actor?.name to it.describe() }
    }

    private fun written(
        type: String,
        text: String,
        state: String? = null,
        remark: String? = null,
    ): String {
        val remarks = if (remark == null) nodes() else nodes("""{"text": "$remark"}""")
        return happenedNode(
            type,
            fields = """"text": "$text", "reviewState": ${state?.let { "\"$it\"" }}, "remarks": $remarks""",
        )
    }
}
