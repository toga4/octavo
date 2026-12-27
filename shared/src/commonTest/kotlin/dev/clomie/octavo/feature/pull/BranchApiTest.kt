package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class BranchApiTest {
    private val sent = mutableListOf<String>()

    @Test
    fun setsBase() =
        runTest {
            api().setBase(pull(), "release")

            assertContains(sent.single(), """"input":{"pullRequestId":"pull-1","baseRefName":"release"}""")
        }

    /** 見ていない push があれば GitHub が断るように、見せていたコミットを添える */
    @Test
    fun updatesWithChosenMethod() =
        runTest {
            api().update(pull(), UpdateMethod.Rebase)

            val input = """{"pullRequestId":"pull-1","expectedHeadOid":"head","updateMethod":"REBASE"}"""
            assertContains(sent.single(), """"input":$input""")
        }

    /** 消したブランチは、同じ名前で、PR の最後のコミットから作り直す */
    @Test
    fun deletesAndRestores() =
        runTest {
            api().delete("head-ref")
            api().restore(pull(), "head-repository")

            assertContains(sent[0], """"input":{"refId":"head-ref"}""")
            val input = """{"repositoryId":"head-repository","name":"refs/heads/line-display","oid":"head"}"""
            assertContains(sent[1], """"input":$input""")
        }

    /** 開いている PR のブランチは消せず、終わった PR のブランチには取り込めない */
    @Test
    fun readsWhatIsPossible() =
        runTest {
            val existing = HeadBranch(id = "head-ref", repositoryId = "head-repository")
            assertEquals(existing.copy(canUpdate = true), pull().headBranch)
            assertEquals(existing.copy(canDelete = true), pull("MERGED").headBranch)

            val deleted = HeadBranch(id = null, repositoryId = "head-repository")
            assertEquals(deleted.copy(canRestore = true), pull("MERGED", MergeAnswer(headRef = null)).headBranch)
            val readOnly = MergeAnswer(permission = "READ", headRef = null)
            assertEquals(deleted, pull("MERGED", readOnly).headBranch)
        }

    private suspend fun api() =
        BranchApi(
            fakeGitHub {
                sent += it
                """{"data": {}}"""
            },
        )

    private suspend fun pull(
        state: String = "OPEN",
        merge: MergeAnswer = MergeAnswer(),
    ): Pull =
        PullApi(fakeGitHub { pullResponse(state = state, merge = merge) }).load(PullRequestRef("toga4", "octavo", 42))
}
