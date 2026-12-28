package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PackageViewModelTest : ViewModelTest() {
    /** container の名前の `/` は、区切りにせずに送る。タグの無い版は、初めは隠す */
    @Test
    fun hidesUntaggedVersions() =
        runTest {
            val (gitHub, engine) =
                fakeRestGitHub { request, _ ->
                    val isVersions = request.url.encodedPath.endsWith("/versions")
                    respond(if (isVersions) VERSIONS else packageResponse(1, "octavo/ci"))
                }
            val viewModel = PackageViewModel(REF, PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            val path = "/orgs/nagi/packages/container/octavo%2Fci"
            assertEquals(listOf(path, "$path/versions"), engine.requestHistory.map { it.url.encodedPath })
            assertEquals(
                listOf(listOf("v2", "latest")),
                viewModel.state.value.shown!!
                    .items
                    .map { it.tags },
            )

            viewModel.showUntagged(true)
            assertEquals(
                listOf(1L, 2L),
                viewModel.state.value.shown!!
                    .items
                    .map { it.id },
            )
        }

    /** リポジトリの中の URL から開いた、利用者の Package */
    @Test
    fun findsOwnerKind() =
        runTest {
            val (gitHub, engine) =
                fakeRestGitHub { request, _ ->
                    val path = request.url.encodedPath
                    when {
                        path.startsWith("/orgs/") -> status(HttpStatusCode.NotFound, "Not Found")
                        path.endsWith("/versions") -> respond("""[{"id": 1, "name": "1.0.0", $CREATED}]""")
                        else -> respond(packageResponse(1, "wrap", owner = "User"))
                    }
                }
            val viewModel = PackageViewModel(PackageRef("nagi", null, PackageType.Npm, "wrap"), PackagesApi(gitHub))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertEquals(
                "/users/nagi/packages/npm/wrap/versions",
                engine.requestHistory
                    .last()
                    .url.encodedPath,
            )
            assertEquals(
                false,
                viewModel.state.value.item!!
                    .ref.isOrganization,
            )
            assertEquals(
                listOf("1.0.0"),
                viewModel.state.value.shown!!
                    .items
                    .map { it.name },
            )
        }

    @Test
    fun buildsInstallCommands() {
        val version = PackageVersion(1, "1.2.0", emptyList(), Instant.fromEpochSeconds(0))
        val image = version.copy(name = "sha256:0123abcd")
        val command = { type: PackageType, item: PackageVersion ->
            PackageRef("Nagi", true, type, "wrap").installCommand(item)
        }

        assertEquals(
            "docker pull ghcr.io/nagi/wrap:v2",
            command(PackageType.Container, image.copy(tags = listOf("v2", "latest"))),
        )
        assertEquals("docker pull ghcr.io/nagi/wrap@sha256:0123abcd", command(PackageType.Container, image))
        assertEquals("npm install @nagi/wrap@1.2.0", command(PackageType.Npm, version))
        assertEquals("dotnet add package wrap --version 1.2.0", command(PackageType.NuGet, version))
        assertEquals("gem install wrap --version \"1.2.0\"", command(PackageType.RubyGems, version))
        assertEquals(null, command(PackageType.Maven, version))
    }

    private companion object {
        val REF = PackageRef("nagi", isOrganization = true, PackageType.Container, "octavo/ci")
        const val CREATED = """"created_at": "2026-01-01T00:00:00Z""""
        const val VERSIONS =
            """[{"id": 1, "name": "sha256:aaaa", $CREATED, "metadata": {"container": {"tags": ["v2", "latest"]}}},
                {"id": 2, "name": "sha256:bbbb", $CREATED, "metadata": {"container": {"tags": []}}}]"""
    }
}
