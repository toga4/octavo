package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CodeReaderTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "feature", "x/src/a.kt")

    /** `/blob/feature/x/src/a.kt` の版は `feature/x` で、パスは `src/a.kt` のことがある */
    @Test
    fun findsBranchWithSlash() =
        runTest {
            val bodies = mutableListOf<String>()
            val gitHub =
                fakeGitHub { body ->
                    bodies += body
                    repository(""""content0": null, "commit0": null, "content1": $BLOB, "commit1": $COMMIT""")
                }

            val found = checkNotNull(gitHub.find(place))

            assertEquals(place.copy(revision = "feature/x", path = "src/a.kt"), found.place)
            assertEquals("c0ffee", found.commit)
            assertEquals(12, found.content.byteSize)
            listOf("feature:x/src/a.kt", "feature/x:src/a.kt", "feature/x/src:a.kt", "feature/x/src/a.kt:").forEach {
                assertContains(bodies.single(), "\"$it\"")
            }
        }

    /** タグの名前も `/` を含むことがあるため、境目をずらした名前ごとに確かめる */
    @Test
    fun tellsTagFromBranch() =
        runTest {
            val bodies = mutableListOf<String>()
            var tag = """{"name": "release/v1"}"""
            val gitHub =
                fakeGitHub { body ->
                    bodies += body
                    repository(""""content1": $BLOB, "commit1": $COMMIT, "tag1": $tag""")
                }
            val link = CodePlace(place.repository, "release", "v1/a.kt")

            assertEquals(true, gitHub.find(link)?.isTag)
            assertContains(bodies.single(), """"tag0":"refs/tags/release"""")
            assertContains(bodies.single(), """"tag1":"refs/tags/release/v1"""")
            tag = "null"
            assertEquals(false, gitHub.find(link)?.isTag)
        }

    /** コミットが決まっていれば、版の名前から探さない。見せる名前は残す */
    @Test
    fun readsGivenCommit() =
        runTest {
            val bodies = mutableListOf<String>()
            val gitHub =
                fakeGitHub { body ->
                    bodies += body
                    repository(""""content0": $BLOB, "commit0": $COMMIT""")
                }

            assertEquals(place, gitHub.find(place, "c0ffee")?.place)
            assertContains(bodies.single(), "\"c0ffee:x/src/a.kt\"")
        }

    @Test
    fun namesDefaultBranch() =
        runTest {
            val gitHub = fakeGitHub { repository(""""content0": $BLOB, "commit0": $COMMIT""") }

            assertEquals("main", gitHub.find(CodePlace(place.repository))?.place?.revision)
        }

    /** コミットの無いリポジトリには、既定のブランチも無い */
    @Test
    fun allowsEmptyRepository() =
        runTest {
            val gitHub =
                fakeGitHub {
                    """{"data": {"repository": {"defaultBranchRef": null, "content0": null, "commit0": null}}}"""
                }

            assertNull(gitHub.find(CodePlace(place.repository)))
        }

    @Test
    fun failsForMissingFile() =
        runTest {
            val gitHub = fakeGitHub { repository(""""content0": null, "commit0": $COMMIT""") }

            val failure = assertFailsWith<GitHubException.Refused> { gitHub.find(place, "c0ffee") }

            assertEquals("x/src/a.kt not found in feature", failure.message)
        }

    private suspend fun GitHubClient.find(
        place: CodePlace,
        commit: String? = null,
    ) = findCode<Blob>(place, "... on Blob { byteSize }", commit)

    private fun repository(objects: String) =
        """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, $objects}}}"""

    @Serializable
    private class Blob(
        val byteSize: Int,
    )

    private companion object {
        const val BLOB = """{"byteSize": 12}"""
        const val COMMIT = """{"oid": "c0ffee"}"""
    }
}
