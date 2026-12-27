package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.attribute.MilestoneApi
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class QueryFinderTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val sent = mutableListOf<String>()
    private var found = emptyMap<RemoteValues, List<Suggestion>>()

    @Test
    fun readsValuesOfRepository() =
        runTest {
            val finder = finder()
            for (values in listOf(
                RemoteValues.People,
                RemoteValues.Labels,
                RemoteValues.Milestones,
                RemoteValues.Languages,
            )) {
                finder.find(values, octavo, "")
                advanceUntilIdle()
            }

            assertEquals(
                mapOf(
                    RemoteValues.People to listOf("ren-m"),
                    RemoteValues.Labels to listOf("不具合"),
                    RemoteValues.Milestones to listOf("1.0"),
                    RemoteValues.Languages to listOf("Kotlin", "HTML"),
                ),
                texts(),
            )
        }

    /** ラベルのように、すべてを 1 回で読むものは、書いている言葉が変わっても読み直さない */
    @Test
    fun readsLabelsOnce() =
        runTest {
            val finder = finder()
            for (word in listOf("", "不", "不具")) {
                finder.find(RemoteValues.Labels, octavo, word)
                advanceUntilIdle()
            }

            assertEquals(1, sent.size)
        }

    @Test
    fun searchesGitHub() =
        runTest {
            val finder = finder()
            for (values in listOf(RemoteValues.People, RemoteValues.Organizations, RemoteValues.Repositories)) {
                finder.find(values, repository = null, "oct")
                advanceUntilIdle()
            }
            assertContains(sent[0], "oct in:login type:user")
            assertContains(sent[1], "oct in:login type:org")
            assertContains(sent[2], "oct in:name sort:stars-desc")
            assertEquals(listOf("toga4/octavo"), texts()[RemoteValues.Repositories])

            for (word in listOf("", "toga4/", "toga4/oc")) {
                finder.find(RemoteValues.Repositories, repository = null, word)
                advanceUntilIdle()
            }
            assertContains(sent[3], "\"user:@me sort:updated-desc\"")
            assertContains(sent[4], "\"user:toga4\"")
            assertContains(sent[5], "\"user:toga4 oc in:name\"")
        }

    /** リポジトリの中のラベルを、GitHub の全体を探すときに並べない */
    @Test
    fun forgetsValuesOfOtherPlace() =
        runTest {
            val finder = finder()
            finder.find(RemoteValues.Labels, octavo, "")
            advanceUntilIdle()

            finder.find(RemoteValues.Organizations, repository = null, "oct")
            advanceUntilIdle()

            assertEquals(setOf(RemoteValues.Organizations), found.keys)
        }

    private fun texts() = found.mapValues { (_, values) -> values.map { it.text } }

    private suspend fun TestScope.finder(): QueryFinder {
        val gitHub =
            fakeGitHub { body ->
                sent += body
                when {
                    "mentionableUsers" in body -> {
                        """{"data": {"viewer": {"login": "hana-k"}, "repository": {"mentionableUsers": {"nodes":
                          [{"login": "ren-m", "name": null, "avatarUrl": "https://example.com/a"}]}}}}"""
                    }

                    "labels(" in body -> {
                        """{"data": {"repository": {"labels": {"pageInfo": {"hasNextPage": false, "endCursor": null},
                          "nodes": [{"id": "l1", "name": "不具合", "color": "d73a4a", "description": null}]}}}}"""
                    }

                    "milestones(" in body -> {
                        """{"data": {"repository": {"milestones": {"pageInfo": {"hasNextPage": false, "endCursor": null},
                          "nodes": [{"id": "m1", "title": "1.0", "dueOn": null}]}}}}"""
                    }

                    "languages(" in body -> {
                        """{"data": {"repository": {"languages": {"nodes": [{"name": "Kotlin"}, {"name": "HTML"}]}}}}"""
                    }

                    else -> {
                        val node =
                            if ("type: REPOSITORY" in body) {
                                """{"name": "octavo", "owner": {"login": "toga4"}}"""
                            } else {
                                """{"__typename": "User", "login": "octo", "avatarUrl": "https://example.com/a"}"""
                            }
                        """{"data": {"search": {"total": 1, "pageInfo": {"hasNextPage": false, "endCursor": null},
                          "nodes": [$node]}}}"""
                    }
                }
            }
        val api = QueryApi(gitHub, LabelApi(gitHub), MilestoneApi(gitHub), PeopleApi(gitHub))
        return QueryFinder(api, scope = this) { found = it }
    }
}
