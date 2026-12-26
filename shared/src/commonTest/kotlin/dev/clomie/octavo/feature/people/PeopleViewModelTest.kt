package dev.clomie.octavo.feature.people

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()
    private var isBroken = false

    /** 下まで送ると、次の人を続ける */
    @Test
    fun readsPages() =
        runTest {
            val viewModel = shown(PeopleGroup.Followers)
            val first = assertNotNull(viewModel.state.value.list)
            assertEquals(listOf("tanuki", "nagi-bot"), first.items.map { it.actor.name })

            viewModel.readMore()
            advanceUntilIdle()

            val list = assertNotNull(viewModel.state.value.list)
            assertEquals(listOf("tanuki", "nagi-bot", "kaede"), list.items.map { it.actor.name })
            assertNull(list.nextPage)
        }

    /** 空の名前と紹介は無いものとして扱い、紹介の改行は空白にする */
    @Test
    fun tidiesText() =
        runTest {
            val (tanuki, bot) =
                shown(PeopleGroup.Following)
                    .state.value.list!!
                    .items

            assertEquals("たぬき", tanuki.name)
            assertEquals("木の葉 を 集める", tanuki.bio)
            assertEquals(true, tanuki.isFollowed)
            assertNull(bot.name)
            assertNull(bot.bio)
        }

    @Test
    fun readsEveryGroup() =
        runTest {
            for (group in PeopleGroup.entries) {
                assertEquals(
                    2,
                    shown(group)
                        .state.value.list
                        ?.items
                        ?.size,
                )
            }

            val fields = listOf("followers(first", "following(first", "membersWithRole(first")
            assertEquals(fields, asked.map { body -> fields.single { it in body } })
        }

    @Test
    fun keepsListWhenRefreshFails() =
        runTest {
            val viewModel = shown(PeopleGroup.Followers)
            isBroken = true

            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertNotNull(viewModel.state.value.progress.error)
            assertEquals(
                2,
                viewModel.state.value.list
                    ?.items
                    ?.size,
            )
        }

    private suspend fun TestScope.shown(group: PeopleGroup): PeopleViewModel {
        val (gitHub, _) =
            fakeRestGitHub { _, body ->
                asked += body
                when {
                    isBroken -> {
                        status(HttpStatusCode.BadGateway, "Bad Gateway")
                    }

                    """"after":"next"""" in body -> {
                        respond(peopleResponse("""{"login": "kaede"}"""))
                    }

                    else -> {
                        respond(
                            peopleResponse(TANUKI, """{"login": "nagi-bot", "name": "", "bio": " "}""", next = "next"),
                        )
                    }
                }
            }
        val viewModel = PeopleViewModel("hana-k", group, CrowdApi(gitHub))
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        const val TANUKI =
            """{"login": "tanuki", "name": "たぬき", "bio": "木の葉\r\nを  集める\n", "viewerIsFollowing": true}"""
    }
}
