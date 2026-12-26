package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class UsageApiTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "src/Row.kt")
    private val file =
        OpenedFile(place, "c0ffee", isTag = false, 9, SourceCode(SourceLine.readAll("src/Row.kt", listOf("a"))))

    /** 検索は、大文字と小文字の違いと、名前の一部だけの一致も返す。行は、読んだ中身から決める */
    @Test
    fun findsUsagesInOtherFiles() =
        runTest {
            val texts =
                listOf(
                    """"fun width() = 1\n// width\nval a = width()"""",
                    """"val widths = Width()"""",
                    "null",
                )
            val queries = mutableListOf<String?>()
            val (gitHub, _) =
                fakeRestGitHub { request, body ->
                    if (request.url.encodedPath == "/search/code") {
                        queries += request.url.parameters["q"]
                        respond(usageSearchResponse("src/Row.kt", "src/Width.kt", "src/Widths.kt", "src/Old.kt"))
                    } else {
                        assertContains(body, """"file0":"c0ffee:src/Width.kt"""")
                        respond(usageFilesResponse(*texts.toTypedArray()))
                    }
                }
            val found = mutableListOf<Usage>()

            val isPartial = UsageApi(gitHub, testDispatcher()).search(file, "width") { found += it }

            assertEquals(
                listOf(Triple("src/Width.kt", 1, true), Triple("src/Width.kt", 3, false)),
                found.map { Triple(it.path, it.number, it.isDefinition) },
            )
            assertEquals(false, isPartial)
            assertEquals(
                listOf<String?>("\"width\" repo:toga4/octavo extension:kt extension:kts extension:gradle"),
                queries,
            )
        }

    /** よく使う名前では、GitHub が 1 ページに返すファイルだけを読む */
    @Test
    fun tellsPartialResult() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { _, _ -> respond("""{"total_count": 371, "items": [{"path": "src/Row.kt"}]}""") }

            assertTrue(UsageApi(gitHub, testDispatcher()).search(file, "width") { error("読むファイルは無い") })
        }

    /** コード検索は、1 分に数回しか使えない。GitHub は、使い切った後を 403 で断る */
    @Test
    fun reportsLimit() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { _, _ ->
                    respond(
                        """{"message": "API rate limit exceeded for user ID 1."}""",
                        HttpStatusCode.Forbidden,
                        headersOf("X-RateLimit-Remaining", "0"),
                    )
                }

            val error =
                assertFailsWith<GitHubException.TooManyRequests> {
                    UsageApi(gitHub, testDispatcher()).search(file, "width") {}
                }

            assertTrue(error.isTemporary)
        }
}
