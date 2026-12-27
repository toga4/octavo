package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class RelatedPullApiTest {
    /** 最近の PR と、題名で見つけた PR を、重ねずに新しい順に並べる */
    @Test
    fun mergesRecentAndFound() =
        runTest {
            var sent = ""
            val recent = nodes(relatedPullNode("a", 41, "行を直す"), relatedPullNode("b", 20, "一覧を足す"))
            val found = nodes(relatedPullNode("c", 30, "一覧を直す"), relatedPullNode("b", 20, "一覧を足す"))
            val api =
                RelatedPullApi(
                    fakeGitHub {
                        sent = it
                        """{"data": {"repository": {"pullRequests": $recent}, "search": $found}}"""
                    },
                )

            val pulls = api.candidates(IssueRef("toga4", "octavo", 12), "一覧")

            assertEquals(listOf(41, 30, 20), pulls.map { it.ref.number })
            assertContains(sent, """"search":"repo:toga4/octavo is:pr in:title (一覧)","hasWord":true""")
        }
}
