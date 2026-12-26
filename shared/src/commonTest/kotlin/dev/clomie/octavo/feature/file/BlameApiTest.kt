package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BlameApiTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "src/new.kt")

    @Test
    fun readsRanges() =
        runTest {
            val bodies = mutableListOf<String>()
            val gitHub =
                fakeGitHub {
                    bodies += it
                    blameResponse(BlameSample(3, 9, "b2", age = 10), BlameSample(1, 2, "a1"))
                }

            val blame = BlameApi(gitHub).blame(place, "c0ffee")

            assertEquals(BlameRange(LineRange(1, 2), "C_a1", "a1", age = 1), blame.at(1))
            assertEquals(BlameRange(LineRange(3, 9), "C_b2", "b2", age = 10), blame.at(9))
            // 開いた後に push があっても、見ているコミットの行と合わせる
            assertContains(bodies.single(), """"commit":"c0ffee"""")
        }

    /** 1 つ前のコミットにファイルが無いと、GitHub は、読めた項目にエラーを添えて返す */
    @Test
    fun readsCommits() =
        runTest {
            val nodes =
                listOf(
                    blamedCommitNode("a1"),
                    blamedCommitNode("b2", isInParent = false),
                    blamedCommitNode("c3", parent = null),
                )
            val gitHub =
                fakeGitHub {
                    """{"data": {"nodes": [${nodes.joinToString()}]},
                      "errors": [{"message": "Could not resolve file for path 'src/new.kt'."}]}"""
                }

            val commits = BlameApi(gitHub).commits("src/new.kt", listOf("C_a1", "C_b2", "C_c3"))

            assertEquals("a1 の題名", commits["C_a1"]?.title)
            assertEquals(
                listOf("a10" to true, "b20" to false, null to false),
                commits.values.map { it.parent to it.isInParent },
            )
        }

    @Test
    fun opensParentWithSameName() =
        runTest {
            val gitHub = fakeGitHub { error("問い合わせは要らない") }

            assertEquals(
                place.copy(revision = "a10"),
                BlameApi(gitHub).before(place, "c0ffee", commit(isInParent = true)),
            )
        }

    /** 前の時点では、別の名前だったファイル */
    @Test
    fun followsRename() =
        runTest {
            val asked = mutableListOf<String>()
            val (gitHub, _) =
                fakeRestGitHub { request, body ->
                    respond(
                        when {
                            request.url.encodedPath.endsWith("/commits/r1") -> {
                                asked += "r1 のファイル"
                                """{"files": [{"filename": "src/new.kt", "previous_filename": "src/old.kt"}]}"""
                            }

                            "history(" in body && "c0ffee 5" in body -> {
                                asked += "最後のコミット"
                                history("r1", total = 7)
                            }

                            "history(" in body -> {
                                asked += "先端のコミット"
                                history("c0ffee", total = 7)
                            }

                            else -> {
                                assertContains(body, """"file":"a10:src/old.kt"""")
                                """{"data": {"repository": {"object": {"oid": "b10b"}}}}"""
                            }
                        },
                    )
                }

            val before = BlameApi(gitHub).before(place, "c0ffee", commit(isInParent = false))

            assertEquals(place.copy(revision = "a10", path = "src/old.kt"), before)
            assertEquals(listOf("先端のコミット", "最後のコミット", "r1 のファイル"), asked)
        }

    /** ファイルを作ったコミットには、前の時点が無い */
    @Test
    fun findsNothingBeforeCreation() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { request, _ ->
                    respond(
                        if (request.url.encodedPath.endsWith("/commits/a1")) {
                            """{"files": [{"filename": "src/new.kt"}]}"""
                        } else {
                            history("a1", total = 1)
                        },
                    )
                }

            assertNull(BlameApi(gitHub).before(place, "c0ffee", commit(isInParent = false)))
        }

    private suspend fun commit(isInParent: Boolean): BlamedCommit {
        val gitHub = fakeGitHub { """{"data": {"nodes": [${blamedCommitNode("a1", isInParent = isInParent)}]}}""" }
        return BlameApi(gitHub).commits("src/new.kt", listOf("C_a1")).getValue("C_a1")
    }

    private fun history(
        commit: String,
        total: Int,
    ) = """{"data": {"repository": {"object": {"history": {"totalCount": $total,
      "pageInfo": {"endCursor": "c0ffee 0"},
      "nodes": [{"oid": "$commit", "parents": {"nodes": [{"oid": "${commit}0"}]}}]}}}}}"""
}
