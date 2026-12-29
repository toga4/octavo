package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PullHistoryApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)

    @Test
    fun readsEveryPageNewestFirst() =
        runTest {
            val gitHub =
                fakeGitHub { body ->
                    if (""""after":"p2"""" in body) {
                        commitsResponse(commitNode("c"))
                    } else {
                        commitsResponse(commitNode("a"), commitNode("b"), next = "p2")
                    }
                }

            val commits = PullHistoryApi(gitHub).load(ref).commits

            assertEquals(listOf("c", "b", "a"), commits.map { it.sha })
            assertEquals("c の題名", commits.first().title)
        }

    @Test
    fun readsReviewedCommit() =
        runTest {
            val reviewed = fakeGitHub { commitsResponse(commitNode("a"), commitNode("b"), reviewed = "a") }
            val unreviewed = fakeGitHub { commitsResponse(commitNode("a")) }

            assertEquals("a", PullHistoryApi(reviewed).load(ref).reviewedCommit)
            assertEquals(null, PullHistoryApi(unreviewed).load(ref).reviewedCommit)
        }

    /** 作者のメールアドレスが GitHub の利用者のものでなければ、コミットに書かれた名前を見せる */
    @Test
    fun readsAuthors() =
        runTest {
            val gitHub =
                fakeGitHub {
                    commitsResponse(
                        commitNode("a"),
                        commitNode("b", author = """{"name": "Hana", "user": null}"""),
                        commitNode("c", author = "null"),
                    )
                }

            assertEquals(
                listOf(Actor.Ghost.name, "Hana", "hana-k"),
                PullHistoryApi(gitHub).load(ref).commits.map { it.author.name },
            )
        }
}
