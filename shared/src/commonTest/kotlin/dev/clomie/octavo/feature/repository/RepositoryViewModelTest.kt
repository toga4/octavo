package dev.clomie.octavo.feature.repository

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryViewModelTest : ViewModelTest() {
    private val pinned = savedFile(serializer<PinnedRepositories>(), PinnedRepositories())
    private var response =
        """{"data": {"repository": {"name": "octavo",
        "owner": {"__typename": "Organization", "login": "nagi", "avatarUrl": null}}}}"""

    /** リンクの綴りは、GitHub に登録された綴りと違うことがある。違う綴りで固定すると、一覧の行と合わない */
    @Test
    fun pinsWithRegisteredName() =
        runTest {
            val viewModel = viewModel()
            viewModel.togglePin()
            advanceUntilIdle()
            assertFalse(viewModel.state.value.isPinned)

            viewModel.refresh()
            advanceUntilIdle()
            viewModel.togglePin()
            advanceUntilIdle()

            assertEquals(listOf(RepositoryRef("nagi", "octavo")), pinned.state.value.repositories)
            assertTrue(viewModel.state.value.isPinned)
            assertFalse(viewModel.state.value.owner.isPerson)
            viewModel.togglePin()
            advanceUntilIdle()
            assertFalse(viewModel.state.value.isPinned)
        }

    /** 開いている数は、Issue や PR を閉じて戻ると変わる。読み直せなくても、読めた見出しを残す */
    @Test
    fun readsCountsAgain() =
        runTest {
            val works = response
            response = """{"errors": [{"message": "Could not resolve to a Repository"}]}"""
            val viewModel = viewModel()

            suspend fun refresh() {
                viewModel.refresh()
                advanceUntilIdle()
            }
            refresh()
            assertEquals("Could not resolve to a Repository", viewModel.state.value.progress.error)

            suspend fun counts(issues: Int): Pair<Int, Int>? {
                val counts = """"issues": {"totalCount": $issues}, "pullRequests": {"totalCount": 2}"""
                response = works.replace(""""name": "octavo"""", """"name": "octavo", $counts""")
                refresh()
                return viewModel.state.value.head
                    ?.let { it.issues to it.pulls }
            }
            assertEquals(4 to 2, counts(issues = 4))
            assertEquals(3 to 2, counts(issues = 3))
            assertNull(viewModel.state.value.progress.error)

            response = """{"errors": [{"message": "Something went wrong"}]}"""
            refresh()
            assertEquals(
                3,
                viewModel.state.value.head
                    ?.issues,
            )
        }

    /** 名前が無いことと、読めなかったことを、見分ける */
    @Test
    fun tellsMissingRepository() =
        runTest {
            response =
                """{"data": {"repository": null}, "errors": [{"type": "NOT_FOUND", "path": ["repository"],
                "message": "Could not resolve to a Repository with the name 'tour/welcome'."}]}"""
            val viewModel = viewModel()
            viewModel.refresh()
            advanceUntilIdle()

            assertTrue(viewModel.state.value.isMissing)
            assertNull(viewModel.state.value.progress.error)
        }

    /** 権限の無いリポジトリと、アーカイブしたリポジトリでは、ワークフローを動かせない */
    @Test
    fun readsWhetherUserCanWrite() =
        runTest {
            val works = response

            suspend fun canWrite(fields: String): Boolean? {
                response = works.replace(""""name": "octavo"""", """"name": "octavo", $fields""")
                val viewModel = viewModel()
                viewModel.refresh()
                advanceUntilIdle()
                return viewModel.state.value.head
                    ?.canWrite
            }
            assertEquals(true, canWrite(""""viewerPermission": "WRITE", "isArchived": false"""))
            assertEquals(false, canWrite(""""viewerPermission": "ADMIN", "isArchived": true"""))
            assertEquals(false, canWrite(""""viewerPermission": "READ", "isArchived": false"""))
        }

    private suspend fun viewModel() =
        RepositoryViewModel(
            RepositoryRef("Nagi", "Octavo"),
            RepositoryApi(
                fakeGitHub { response },
            ),
            pinned,
        )
}
