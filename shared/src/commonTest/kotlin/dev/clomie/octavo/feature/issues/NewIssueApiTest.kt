package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class NewIssueApiTest {
    @Test
    fun listsRepositories() =
        runTest { assertEquals(listOf(OCTAVO, WEB), NewIssueApi(fakeGitHub(::newIssueResponse)).repositories()) }

    /** 白紙は、雛形の後に並べる。リポジトリが白紙を禁じていても、選べる雛形が無ければ、白紙から書く */
    @Test
    fun offersBlankWhenAllowedOrAlone() =
        runTest {
            suspend fun templates(
                templates: List<IssueTemplate>,
                allowsBlank: Boolean,
            ) = NewIssueApi(fakeGitHub { newIssueResponse(it, mapOf(OCTAVO to templates), allowsBlank) })
                .templates(OCTAVO)

            assertEquals(listOf(BUG, WISH, IssueTemplate.Blank), templates(listOf(BUG, WISH), allowsBlank = true))
            assertEquals(listOf(BUG), templates(listOf(BUG), allowsBlank = false))
            assertEquals(listOf(IssueTemplate.Blank), templates(emptyList(), allowsBlank = false))
        }

    @Test
    fun createsIssue() =
        runTest {
            val sent = mutableListOf<String>()
            val api =
                NewIssueApi(
                    fakeGitHub {
                        if ("mutation" in it) sent += it
                        newIssueResponse(it)
                    },
                )

            assertEquals(IssueRef("toga4", "octavo", 12), api.create(OCTAVO, BUG, "Title", "Description"))
            val _ = api.create(OCTAVO, IssueTemplate.Blank, "Title", "")

            assertContains(
                sent.first(),
                """"input":{"repositoryId":"id-of-octavo","title":"Title","body":"Description","issueTemplate":"不具合"}""",
            )
            assertFalse("issueTemplate" in sent.last())
        }
}
