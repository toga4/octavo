package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()

    /** フォローの付け外しに送った mutation の名前と、対象の ID */
    private val follows = mutableListOf<Pair<String, String>>()

    @Test
    fun showsUser() =
        runTest {
            val state = shown("HANA-K") { profileResponse() }

            val profile = assertNotNull(state.profile)
            assertEquals("花田 花", profile.name)
            // リンクから開いたときは、GitHub に登録された綴りに直す
            assertEquals("https://github.com/hana-k", state.url(ProfileTab.Overview))
            assertEquals("https://github.com/hana-k?tab=stars", state.url(ProfileTab.Stars))
            assertEquals(
                ProfileTab.entries
                    .associateWith { profile.count(it) }
                    .values
                    .toList(),
                listOf(null, 44, null, 168),
            )
            assertEquals(Crowd.Follows(followers = 1200, following = 8), profile.crowd)
            assertEquals(listOf("nagi" to true), profile.organizations.map { it.name to it.hasPage })
            assertEquals(true, profile.about.status?.isBusy)
            assertEquals(
                listOf(
                    ProfileLink("hana.example.com", "https://hana.example.com/"),
                    ProfileLink("X @hana", "https://x.com/hana"),
                ),
                profile.about.links,
            )
            assertEquals("hana@example.com", state.email)
            assertNull(state.progress.error)
        }

    @Test
    fun showsPinnedItems() =
        runTest {
            val showcase = assertNotNull(shown("hana-k") { profileResponse() }.profile).showcase

            assertTrue(showcase.isPinned)
            val (repository, gist) = showcase.items
            val summary: RepositorySummary = assertIs<ShowcaseItem.Repository>(repository).summary
            assertEquals(RepositoryRef("hana-k", "wrap"), summary.ref)
            assertEquals(2_580, summary.popularity.stars)
            assertEquals("wrap.kts", assertIs<ShowcaseItem.Gist>(gist).title)
        }

    /** 自分と同じ名前のリポジトリの README を、ページに載せる */
    @Test
    fun showsReadme() =
        runTest {
            val readme = shown("hana-k") { profileResponse() }.readme

            assertEquals("hana-k/README.md", readme?.label)
            assertEquals("https://github.com/hana-k/hana-k/blob/HEAD/README.md", readme?.url)
            assertTrue("/repos/hana-k/hana-k/readme" in asked)
        }

    /** 非公開のリポジトリの README は、Web でもページに載らない */
    @Test
    fun hidesPrivateReadme() =
        runTest {
            val state = shown("hana-k", isReadmePrivate = true) { profileResponse() }

            assertNull(state.readme)
            assertNull(state.progress.error)
        }

    /** 読めない項目があっても、読めた項目は見せる */
    @Test
    fun showsReadablePartOfOrganization() =
        runTest {
            val state = shown("nagi") { ORGANIZATION_RESPONSE }

            val profile = assertNotNull(state.profile)
            assertEquals(Crowd.Members(0), profile.crowd)
            // Web と同じく、organization には star の一覧が無い
            assertEquals(listOf(ProfileTab.Overview, ProfileTab.Repositories, ProfileTab.Projects), profile.tabs)
            assertEquals("https://github.com/orgs/nagi/repositories", state.url(ProfileTab.Repositories))
            assertEquals(listOf("hello@example.com", "X @nagi"), profile.about.links.map { it.text })
            assertTrue(profile.showcase.items.isEmpty())
            assertEquals(".github/profile/README.md", state.readme?.label)
            assertNull(state.progress.error)
        }

    @Test
    fun findsOwnPage() =
        runTest {
            val state = shown(login = null) { profileResponse("toga4", root = "viewer") }

            assertEquals("toga4", state.login)
            assertTrue(asked.none { "repositoryOwner" in it })
        }

    /** GitHub の案内のページの名前など */
    @Test
    fun tellsMissingName() =
        runTest {
            val state = shown("no-such-name") { """{"data": {"repositoryOwner": null}}""" }

            assertTrue(state.isMissing)
            assertEquals("https://github.com/no-such-name", state.url(ProfileTab.Overview))
        }

    @Test
    fun followsAndUnfollows() =
        runTest {
            val viewModel = loadedViewModel("hana-k") { profileResponse() }

            viewModel.setFollowed(true)
            advanceUntilIdle()
            val followed = assertNotNull(viewModel.state.value.profile)
            assertTrue(followed.isFollowed)
            assertEquals(Crowd.Follows(followers = 1201, following = 8), followed.crowd)

            viewModel.setFollowed(false)
            advanceUntilIdle()
            val left = assertNotNull(viewModel.state.value.profile)
            assertFalse(left.isFollowed)
            assertEquals(Crowd.Follows(followers = 1200, following = 8), left.crowd)
            assertEquals(listOf("followUser" to "U_1", "unfollowUser" to "U_1"), follows)
        }

    @Test
    fun followsOrganization() =
        runTest {
            val viewModel = loadedViewModel("nagi") { ORGANIZATION_RESPONSE }

            viewModel.setFollowed(true)
            advanceUntilIdle()

            assertEquals(
                true,
                viewModel.state.value.profile
                    ?.isFollowed,
            )
            assertEquals(listOf("followOrganization" to "O_1"), follows)
        }

    /** 読み直しに失敗しても、見せていた内容を消さない */
    @Test
    fun keepsPageOnFailure() =
        runTest {
            var isBroken = false
            val viewModel = viewModel("hana-k") { if (isBroken) null else profileResponse() }
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            isBroken = true
            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertNotNull(viewModel.state.value.progress.error)
            assertNotNull(viewModel.state.value.profile)
            assertNotNull(viewModel.state.value.readme)
        }

    private suspend fun TestScope.shown(
        login: String?,
        isReadmePrivate: Boolean = false,
        page: () -> String,
    ): ProfileUiState = loadedViewModel(login, isReadmePrivate, page).state.value

    private suspend fun TestScope.loadedViewModel(
        login: String?,
        isReadmePrivate: Boolean = false,
        page: () -> String,
    ): ProfileViewModel {
        val viewModel = viewModel(login, isReadmePrivate, page)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun viewModel(
        login: String?,
        isReadmePrivate: Boolean = false,
        /** ページの問い合わせへの応答。null なら、GitHub の不調にする */
        page: () -> String?,
    ): ProfileViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                asked += path + body
                val follow = Follow.find(body)?.destructured
                when {
                    follow != null -> {
                        val (name, id) = follow
                        follows += name to id
                        respond("""{"data": {"$name": {}}}""")
                    }

                    "defaultBranchRef" in body -> {
                        respond(head(isReadmePrivate))
                    }

                    path == "/graphql" -> {
                        page()?.let { respond(it) }
                            ?: status(HttpStatusCode.BadGateway, "Bad Gateway")
                    }

                    path.startsWith("/users/") -> {
                        respond("""{"email": "hana@example.com"}""")
                    }

                    else -> {
                        respond("""<div data-path="README.md"><p>こんにちは</p></div>""")
                    }
                }
            }
        return ProfileViewModel(login, ProfileApi(gitHub, DocumentApi(gitHub, testDispatcher())))
    }

    private companion object {
        val Follow = Regex("""(\w*follow\w*)\(input: .*"(?:userId|organizationId)":"(\w+)"""", RegexOption.IGNORE_CASE)
    }

    private fun head(isPrivate: Boolean) =
        """{"data": {"repository": {"isPrivate": $isPrivate, "defaultBranchRef": {"target": {"oid": "c0ffee"}}}}}"""
}
