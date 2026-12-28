package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class PackagesViewModelTest : ViewModelTest() {
    /** 選ぶメニューは、見せている種類が並んでいないと描けない */
    @Test
    fun movesToRemainingTypeAtOnce() =
        runTest {
            var left = "container"
            val (gitHub, _) =
                fakeRestGitHub { request, _ ->
                    val isLeft = request.url.parameters["package_type"] == left
                    respond(if (isLeft) "[${packageResponse(1, "octavo/ci")}]" else "[]")
                }
            val viewModel = PackagesViewModel("nagi", isOrganization = true, PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(PackageType.Container, viewModel.state.value.type)

            val states = mutableListOf<PackagesUiState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect(states::add) }
            left = "npm"
            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertEquals(PackageType.Npm, viewModel.state.value.type)
            assertEquals(emptyList(), states.filter { it.type !in it.types })
        }

    /** GitHub は種類ごとにしか返さない。中身のある種類だけを選べるようにする */
    @Test
    fun listsTypesWithPackages() =
        runTest {
            val (gitHub, engine) =
                fakeRestGitHub { request, _ ->
                    val page = request.url.parameters["page"]
                    respond(
                        when (request.url.parameters["package_type"]) {
                            "npm" if page == "1" -> List(50) { packageResponse(it, "wrap-$it") }.toString()
                            "npm" -> "[${packageResponse(50, "wrap-50")}]"
                            "container" -> "[${packageResponse(99, "octavo/ci", isLinked = false)}]"
                            else -> "[]"
                        },
                    )
                }
            val viewModel = PackagesViewModel("nagi", isOrganization = true, PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf(PackageType.Container, PackageType.Npm), state.types)
            val item = state.list!!.items.single()
            assertEquals(PackageRef("nagi", true, PackageType.Container, "octavo/ci"), item.ref)
            assertEquals(null, item.repository)
            assertEquals(null, item.versionCount)
            assertEquals(
                "/orgs/nagi/packages",
                engine.requestHistory
                    .first()
                    .url.encodedPath,
            )

            // 種類を切り替えても、1 ページ目は読み直さない
            viewModel.showType(PackageType.Npm)
            advanceUntilIdle()
            assertEquals(PackageType.entries.size, engine.requestHistory.size)
            assertEquals(
                RepositoryRef("nagi", "octavo"),
                viewModel.state.value.list!!
                    .items
                    .first()
                    .repository,
            )
            viewModel.readMore()
            advanceUntilIdle()
            assertEquals(
                51,
                viewModel.state.value.list!!
                    .items.size,
            )
            assertEquals(
                null,
                viewModel.state.value.list!!
                    .nextPage,
            )
        }

    @Test
    fun showsNothingWithoutPackages() =
        runTest {
            val (gitHub, _) = fakeRestGitHub { _, _ -> respond("[]") }
            val viewModel = PackagesViewModel("toga4", isOrganization = false, PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.type)
            assertEquals(
                emptyList(),
                viewModel.state.value.list
                    ?.items,
            )
        }

    /** 公開していないものを除いた一覧が、成功として返っても、許可が足りないことを見せる */
    @Test
    fun noticesMissingScopeInSuccess() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { _, _ ->
                    respond("[]", HttpStatusCode.OK, headersOf("X-OAuth-Scopes", "repo, read:org"))
                }
            val viewModel = PackagesViewModel("nagi", isOrganization = true, PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertEquals("More access is needed on GitHub", viewModel.state.value.progress.error)
        }

    /** 許可の無い古いログインでは、利用者が読み直したときだけ頼む。許可があるのに断られたら、頼まない */
    @Test
    fun asksScopesOnlyByUser() =
        runTest {
            var granted = "repo, read:org"
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
            val gitHub =
                GitHubClient(
                    testEngine {
                        respond(
                            """{"message": "Forbidden"}""",
                            HttpStatusCode.Forbidden,
                            headersOf("X-OAuth-Scopes", granted),
                        )
                    },
                    session,
                )
            val viewModel = PackagesViewModel("nagi", isOrganization = true, PackagesApi(gitHub))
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

            granted = "repo, read:packages"
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals("Forbidden", viewModel.state.value.progress.error)
            assertEquals(false, needsScopes())
        }
}

/** GitHub の REST が返す Package。リポジトリにつながっていなければ、項目そのものが無い */
internal fun packageResponse(
    id: Int,
    name: String,
    isLinked: Boolean = true,
    owner: String = "Organization",
): String {
    val repository =
        """, "version_count": 3,
        "repository": {"name": "octavo", "owner": {"login": "nagi", "type": "$owner"}}"""
    return """{"id": $id, "name": "$name", "owner": {"login": "nagi", "type": "$owner"}, "visibility": "public",
        "html_url": "https://github.com/$id"${if (isLinked) repository else ""}}"""
}
