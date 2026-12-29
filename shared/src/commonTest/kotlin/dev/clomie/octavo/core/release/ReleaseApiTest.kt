package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseApiTest {
    private val repository = RepositoryRef("toga4", "octavo")
    private var release = releaseResponse()
    private val paths = mutableListOf<String>()

    @Test
    fun readsFilesToSave() =
        runTest {
            val read = api().load(ReleaseRef(repository, "v0.1.202"))

            assertEquals("v0.1.202", read.title)
            assertEquals(ReleaseKind.Latest, read.kind)
            assertEquals(listOf("octavo.apk", "mapping.txt"), read.files.map { it.name })
            assertEquals(listOf("/repos/toga4/octavo/releases/7/assets"), paths)
            val apk = read.files.first()
            assertEquals(listOf("repos", "toga4", "octavo", "releases", "assets", "22"), apk.file.path)
            assertEquals("application/octet-stream", apk.file.accept)
            assertEquals(5, apk.downloadCount)
            assertEquals(
                listOf("repos", "toga4", "octavo", "zipball", "refs", "tags", "v0.1.202"),
                read.sources
                    .first()
                    .file.path,
            )
            assertEquals(
                3,
                read.reactions.items
                    .single()
                    .count,
            )
            // GitHub が返さない種類は、付けられない
            assertEquals(listOf(ReactionKind.Hooray), read.reactions.choices)
        }

    @Test
    fun readsLatest() =
        runTest {
            release = releaseResponse(tag = "ui/v2", name = "2 番目の版")

            val read = api().latest(repository)

            assertEquals("2 番目の版", read?.title)
            assertEquals(listOf("octavo-ui-v2.zip", "octavo-ui-v2.tar.gz"), read?.sources?.map { it.file.name })
        }

    @Test
    fun allowsEditingByWriter() =
        runTest {
            val ref = ReleaseRef(repository, "v0.1.202")
            assertFalse(api().load(ref).canEdit)

            release = releaseResponse(permission = "WRITE")

            assertTrue(api().load(ref).canEdit)
        }

    @Test
    fun tellsMissingRelease() =
        runTest {
            release = """{"data": {"repository": {"release": null}}}"""

            assertNull(api().latest(repository))
            val failure = assertFailsWith<GitHubException> { api().load(ReleaseRef(repository, "v9")) }
            assertEquals("Release v9 not found", failure.message)
        }

    /** 名前にタグの版だけを書いた Release では、タグを題名にする */
    @Test
    fun choosesTitle() {
        assertEquals("v0.1.202", releaseTitle("0.1.202", "v0.1.202"))
        assertEquals("v0.1.202", releaseTitle(" ", "v0.1.202"))
        assertEquals("v0.1.202", releaseTitle(null, "v0.1.202"))
        assertEquals("CLI 2.108.0", releaseTitle("CLI 2.108.0", "v2.108.0"))
    }

    private suspend fun api() =
        ReleaseApi(
            fakeRestGitHub { request, _ ->
                val path = request.url.encodedPath
                if (path == "/graphql") {
                    respond(release)
                } else {
                    paths += path
                    respond(ASSETS)
                }
            }.first,
        )
}
