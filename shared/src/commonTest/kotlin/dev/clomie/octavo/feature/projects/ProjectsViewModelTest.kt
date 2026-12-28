package dev.clomie.octavo.feature.projects

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.nodes
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectsViewModelTest : ViewModelTest() {
    private val sent = mutableListOf<String>()

    @Test
    fun listsProjectsOfOwner() =
        runTest {
            val viewModel = ProjectsViewModel(ProjectPlace.Owner("nagi"), api())
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertContains(sent.single(), """"login":"nagi"""")
            assertContains(sent.single(), """"query":"is:open"""")
            assertEquals(
                listOf(
                    ProjectRef("nagi", isOrganization = true, 4) to null,
                    ProjectRef("toga4", isOrganization = false, 1) to "私用",
                ),
                viewModel.state.value.list
                    ?.items
                    ?.map { it.ref to it.description },
            )
        }

    @Test
    fun switchesToClosedProjectsOfRepository() =
        runTest {
            val viewModel = ProjectsViewModel(ProjectPlace.Repository(RepositoryRef("toga4", "octavo")), api())
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            viewModel.showClosed(true)
            advanceUntilIdle()

            assertContains(sent.last(), """"owner":"toga4"""")
            assertContains(sent.last(), """"query":"is:closed"""")
            assertEquals(2, sent.size)
        }

    /** タブを横に送って通り過ぎただけでは頼まず、利用者が読み直したときに 1 回だけ頼む */
    @Test
    fun asksScopesOnlyByUser() =
        runTest {
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
            val gitHub = GitHubClient(testEngine { respond(MISSING_SCOPE) }, session)
            val viewModel = ProjectsViewModel(ProjectPlace.Owner("nagi"), ProjectsApi(gitHub))
            val needsScopes = { assertIs<Session.State.SignedIn>(session.state.value).needsScopes }

            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals("More access is needed on GitHub", viewModel.state.value.progress.error)
            assertEquals(false, needsScopes())

            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(true, needsScopes())

            session.keepScopes()
            advanceUntilIdle()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(false, needsScopes())
            assertEquals("More access is needed on GitHub", viewModel.state.value.progress.error)
        }

    private suspend fun api() =
        ProjectsApi(
            fakeGitHub { body ->
                sent += body
                """{"data": {"place": {"projectsV2": ${nodes(
                    summary(4, "Organization", "nagi", ""),
                    summary(1, "User", "toga4", "私用"),
                )}}}}"""
            },
        )

    private fun summary(
        number: Int,
        type: String,
        owner: String,
        description: String,
    ) = """{"id": "project-$number", "number": $number, "title": "差分の見せ方", "shortDescription": "$description",
        "closed": false, "public": true, "updatedAt": "2026-01-01T00:00:00Z", "items": {"totalCount": 3},
        "owner": {"__typename": "$type", "login": "$owner"}}"""

    private companion object {
        const val MISSING_SCOPE =
            """{"errors": [{"type": "INSUFFICIENT_SCOPES", "message": "read:project is required"}]}"""
    }
}
