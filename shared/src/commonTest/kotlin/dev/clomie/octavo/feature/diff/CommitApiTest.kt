package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownBlock.Paragraph
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class CommitApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")

    @Test
    fun readsDetail() =
        runTest {
            assertEquals(
                CommitDetail(
                    message = emptyList(),
                    author = Actor("hana-k", avatarUrl = null, isPerson = true),
                    committedAt = Instant.parse("2026-01-10T00:00:00Z"),
                    checks = CheckSummary(failed = listOf("lint"), running = 0, passed = 1),
                    pulls =
                        listOf(
                            CommitPull(
                                PullRequestRef("toga4", "octavo", 42),
                                "長い行の見せ方を選べるようにする",
                                PullState.Merged,
                            ),
                        ),
                    parents = listOf(ParentCommit("0123456789", "前の変更")),
                ),
                detail(commitResponse()),
            )
        }

    /** CI を動かしていないコミットと、GitHub の利用者ではない人のコミット */
    @Test
    fun readsPlainCommit() =
        runTest {
            val author = """{"name": "Aoi", "avatarUrl": null, "user": null}"""

            val detail = detail(commitResponse(author = author, checks = "null", pulls = "null"))

            // 名前が同じ、別の利用者のページを開かない
            assertEquals(Actor("Aoi", avatarUrl = null, isPerson = true, hasPage = false), detail?.author)
            assertEquals(true, detail?.checks?.isEmpty)
            assertEquals(emptyList(), detail?.pulls)
        }

    @Test
    fun readsNothingWhenCommitIsMissing() =
        runTest { assertNull(detail("""{"data": {"repository": {"object": null}}}""")) }

    /** GitHub は、コミットの文の改行を、要素にせずに返す */
    @Test
    fun keepsLinesOfMessage() {
        assertEquals("理由\n\n- 1 つ目\n\u00A0\u00A0- 続き", textOf(readCommitMessage("理由\n\n- 1 つ目\n  - 続き\n")))
        assertEquals(emptyList(), readCommitMessage(""))
    }

    /** GitHub は長い題名を途中で切り、残りを文の 1 行目に置く */
    @Test
    fun omitsRestOfTitle() {
        assertEquals(
            "理由",
            textOf(
                readCommitMessage(
                    "…切り出す (<a href=\"https://github.com/toga4/octavo/pull/42\">#42</a>)\n\n理由",
                    isTitleCut = true,
                ),
            ),
        )
        assertEquals(
            emptyList(),
            readCommitMessage("<a href=\"https://github.com/toga4/octavo/pull/42\">…#42</a>", isTitleCut = true),
        )
        // 書いた人が、題名を「…」で終えた
        assertEquals("理由", textOf(readCommitMessage("理由", isTitleCut = true)))
    }

    private fun textOf(blocks: List<MarkdownBlock>) = (blocks.single() as Paragraph).text.joinToString("") { it.text }

    private suspend fun detail(response: String): CommitDetail? {
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        return CommitApi(GitHubClient(testEngine { respond(response) }, session)).detail(octavo, "abc1234")
    }
}
