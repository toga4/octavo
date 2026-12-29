package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class TalkApiTest {
    /** PR の状態と、書き込めるかを決める項目 */
    private var pull = ""

    @Test
    fun sortsEveryKindByLastPost() =
        runTest {
            val talks =
                load(
                    threads =
                        nodes(
                            thread(
                                "thread",
                                comments = nodes(threadComment("質問", minute = 0), threadComment("Reply", minute = 2)),
                            ),
                            thread("spam", comments = nodes(threadComment("宣伝", minute = 0, isMinimized = true))),
                        ),
                    comments = nodes(comment("late", minute = 3), comment("hidden", minute = 0, isMinimized = true)),
                    // 承認だけのレビューは、文を持たない
                    reviews = nodes(comment("review", minute = 1), comment("approval", minute = 0, body = "")),
                )

            assertEquals(listOf("late", "thread", "review"), talks.map { it.id })
            assertEquals(listOf("thread"), talks.filter { it.isUnresolved }.map { it.id })
        }

    /** レビューに添えた文だけに、承認か変更の要求かを付ける */
    @Test
    fun readsVerdict() =
        runTest {
            val talks =
                load(
                    threads = nodes(),
                    comments = nodes(comment("comment", minute = 0)),
                    reviews =
                        nodes(
                            comment("commented", minute = 1, state = "COMMENTED"),
                            comment("approved", minute = 2, state = "APPROVED"),
                            comment("requested", minute = 3, state = "CHANGES_REQUESTED"),
                        ),
                )

            assertEquals(
                listOf(Reviewer.State.ChangesRequested, Reviewer.State.Approved, null, null),
                talks.map { it.posts.single().verdict },
            )
        }

    /** 文を指すリンクと、コードへのコメントを含むレビューを指すリンクを見分けられる */
    @Test
    fun readsAnchors() =
        runTest {
            val pull = "https://github.com/toga4/octavo/pull/42"
            val fields =
                """"url": "$pull#discussion_r1", "pullRequestReview": {"url": "$pull#pullrequestreview-2"}, """
            val posts =
                load(threads = nodes(thread("thread", comments = nodes(threadComment("質問", fields = fields)))))
                    .single()
                    .posts

            assertEquals(listOf("discussion_r1" to "pullrequestreview-2"), posts.map { it.anchor to it.review })
        }

    @Test
    fun readsReactions() =
        runTest {
            val groups =
                """[
                  {"content": "ROCKET", "viewerHasReacted": true, "reactors": {"totalCount": 1}},
                  {"content": "THUMBS_UP", "viewerHasReacted": false, "reactors": {"totalCount": 2}},
                  {"content": "HEART", "viewerHasReacted": false, "reactors": {"totalCount": 0}},
                  {"content": "NEW_KIND", "viewerHasReacted": false, "reactors": {"totalCount": 3}}
                ]"""
            val talks = load(comments = nodes(comment("a", minute = 0, reactionGroups = groups)))

            assertEquals(
                Reactions(
                    "a",
                    listOf(
                        Reaction(ReactionKind.ThumbsUp, 2, isMine = false),
                        Reaction(ReactionKind.Rocket, 1, isMine = true),
                    ),
                    canReact = true,
                    choices = listOf(ReactionKind.ThumbsUp, ReactionKind.Heart, ReactionKind.Rocket),
                ),
                talks
                    .single()
                    .posts
                    .single()
                    .reactions,
            )
        }

    @Test
    fun readsPlaceInCode() =
        runTest {
            val comments = nodes(threadComment("質問"))
            val places =
                load(
                    threads =
                        nodes(
                            thread("moved", """"line": 8, "originalStartLine": 2, "originalLine": 3""", comments),
                            thread("outdated", """"line": null, "originalLine": 2""", comments, side = "LEFT"),
                            thread("file", """"line": null, "originalLine": null""", comments),
                        ),
                ).associate { it.id to it.place }

            assertEquals(
                mapOf(
                    "moved" to
                        TalkPlace(DiffPosition("src/Line.kt", DiffSide.After, 8), 2..3, listOf("new line", "same")),
                    "outdated" to
                        TalkPlace(DiffPosition("src/Line.kt", DiffSide.Before, null), 2..2, listOf("old line")),
                    "file" to TalkPlace(DiffPosition("src/Line.kt", DiffSide.After, null), null, emptyList()),
                ),
                places,
            )
            assertEquals(
                listOf("Line.kt:2–3", "Line.kt:2", "Line.kt"),
                places.values.map { it?.label },
            )
        }

    @Test
    fun readsEveryReply() =
        runTest {
            val first = nodes(threadComment("1", login = null), next = "cursor-1")
            val talks =
                load(threads = nodes(thread("thread", comments = first))) {
                    """{"data": {"node": {"comments": ${nodes(threadComment("2"))}}}}"""
                }

            assertEquals(
                listOf(Actor.Ghost.name to readMarkdown("1"), "hana-k" to readMarkdown("2")),
                talks.single().posts.map { it.author.name to it.body },
            )
        }

    private suspend fun load(
        threads: String = nodes(),
        comments: String = nodes(),
        reviews: String = nodes(),
        replies: () -> String = { error("続きは無い") },
    ): List<Talk> {
        val gitHub =
            fakeGitHub { body ->
                val list =
                    when {
                        "list: reviewThreads" in body -> threads
                        "list: comments" in body -> comments
                        "list: reviews" in body -> reviews
                        else -> return@fakeGitHub replies()
                    }
                """{"data": {"repository": {"pullRequest": {$pull"headRefOid": "head", "list": $list}}}}"""
            }
        val loaded = TalkApi(gitHub).load(PullRequestRef("toga4", "octavo", 42))
        assertEquals("head", loaded.headCommit)
        return loaded.talks
    }

    @Test
    fun readsWhatViewerCanDo() =
        runTest {
            val comments = nodes(threadComment("質問"), threadComment("書きかけの返信", state = "PENDING"))
            val talks =
                load(
                    threads =
                        nodes(
                            thread("open", comments = comments),
                            thread("done", comments = comments, isResolved = true),
                        ),
                    comments = nodes(comment("comment", minute = 1)),
                ).associateBy { it.id }

            assertEquals(
                listOf(true, true, false),
                listOf("open", "done", "comment").map { talks.getValue(it).canReply },
            )
            // 解決済みの会話は、未解決に戻せるかどうかで決まる
            assertEquals(
                listOf(true, false, false),
                listOf("open", "done", "comment").map { talks.getValue(it).canResolve },
            )
            assertEquals(listOf(false, true), talks.getValue("open").posts.map { it.isPending })
        }

    /** PR のブランチに書き込めて、今の PR にある行への、解決していない提案だけを取り込める */
    @Test
    fun tellsApplicableSuggestions() =
        runTest {
            val comments = nodes(threadComment("提案"))
            val threads =
                nodes(
                    thread("open", comments = comments),
                    thread("done", comments = comments, isResolved = true),
                    thread("removed", comments = comments, side = "LEFT"),
                    thread("outdated", """"line": 2, "originalLine": 2, "isOutdated": true""", comments),
                    thread("mixed", """"line": 2, "startDiffSide": "LEFT", "originalLine": 2""", comments),
                )

            assertEquals(emptyList(), load(threads = threads).filter { it.canApply })
            pull = """"state": "OPEN", "viewerCanEditFiles": true, "isInMergeQueue": false, """
            assertEquals(listOf("open"), load(threads = threads).filter { it.canApply }.map { it.id })
            pull = """"state": "MERGED", "viewerCanEditFiles": true, "isInMergeQueue": false, """
            assertEquals(emptyList(), load(threads = threads).filter { it.canApply })
        }

    @Test
    fun writesToGitHub() =
        runTest {
            val sent = mutableListOf<String>()
            val api =
                TalkApi(
                    fakeGitHub { body ->
                        sent += body
                        """{"data": {"repository": {"pullRequest": {"id": "pull-1"}}}}"""
                    },
                )
            val ref = PullRequestRef("toga4", "octavo", 42)

            api.send(ref, Recipient.Whole, "全体へ")
            api.send(ref, Recipient.Thread("thread-1"), "Reply")
            api.setResolved("thread-1", isResolved = true)
            api.setResolved("thread-1", isResolved = false)

            val mutations = sent.filter { "mutation" in it }
            listOf(
                "addComment" to """"input":{"subjectId":"pull-1","body":"全体へ"}""",
                "addPullRequestReviewThreadReply" to
                    """"input":{"pullRequestReviewThreadId":"thread-1","body":"Reply"}""",
                "resolveReviewThread" to """"input":{"threadId":"thread-1"}""",
                "unresolveReviewThread" to """"input":{"threadId":"thread-1"}""",
            ).zip(mutations).forEach { (expected, mutation) ->
                assertContains(mutation, "${expected.first}(input")
                assertContains(mutation, expected.second)
            }
            assertEquals(4, mutations.size)
        }

    private fun thread(
        id: String,
        lines: String = """"line": 2, "originalLine": 2""",
        comments: String,
        side: String = "RIGHT",
        isResolved: Boolean = false,
    ) = """{"id": "$id", "isResolved": $isResolved, "viewerCanReply": true,
        "viewerCanResolve": ${!isResolved}, "viewerCanUnresolve": false, "path": "src/Line.kt", "diffSide": "$side", $lines,
        "comments": $comments}"""

    private fun threadComment(
        body: String,
        minute: Int = 0,
        login: String? = "hana-k",
        isMinimized: Boolean = false,
        state: String = "SUBMITTED",
        fields: String = "",
    ) =
        """{$fields"id": "comment-$minute", "state": "$state", "author": ${author(login)}, "createdAt": "2026-01-01T00:0$minute:00Z", "bodyHTML": "$body",
        "isMinimized": $isMinimized, "viewerCanUpdate": true, "viewerCanDelete": true, "viewerDidAuthor": true, "viewerCanReact": true,
        "diffHunk": "@@ -1,3 +1,3 @@\n first\n-old line\n+new line\n same"}"""

    private fun comment(
        id: String,
        minute: Int,
        body: String = "Description",
        isMinimized: Boolean = false,
        reactionGroups: String = "[]",
        state: String? = null,
    ) =
        """{"id": "$id", ${state?.let { """"state": "$it",""" }.orEmpty()} "reactionGroups": $reactionGroups, "author": ${author(
            "hana-k",
        )}, "createdAt": "2026-01-01T00:0$minute:00Z", "bodyHTML": "$body",
        "isMinimized": $isMinimized, "viewerCanUpdate": true, "viewerCanDelete": true, "viewerDidAuthor": true, "viewerCanReact": true}"""

    private fun author(login: String?) = login?.let { """{"__typename": "User", "login": "$it"}""" }
}
