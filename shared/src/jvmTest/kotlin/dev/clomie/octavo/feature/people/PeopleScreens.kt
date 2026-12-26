package dev.clomie.octavo.feature.people

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class PeopleScreens {
    @Test
    fun followers() = render("people", state)

    @Test
    fun light() = render("people-light", state, darkTheme = false)

    @Test
    fun members() = render("people-members", state, PeopleGroup.Members)

    @Test
    fun empty() = render("people-empty", PeopleUiState(PagedList(emptyList(), nextPage = null)))

    @Test
    fun failed() = render("people-failed", PeopleUiState(progress = Progress(error = "通信に失敗した")))

    private fun render(
        name: String,
        state: PeopleUiState,
        group: PeopleGroup = PeopleGroup.Followers,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        PeopleScreen("hana-k", group, onBack = {}, onOpenInBrowser = {}) {
            PeopleList(state, onRefresh = {}, onReadMore = {})
        }
    }

    private companion object {
        fun person(
            login: String,
            name: String? = null,
            bio: String? = null,
            isFollowed: Boolean = false,
        ) = PersonItem(Actor(login, avatarUrl = null, isPerson = true), name, bio, isFollowed)

        val state =
            PeopleUiState(
                PagedList(
                    listOf(
                        person("tanuki", "たぬき", "木の葉を集める", isFollowed = true),
                        person("kaede"),
                        person(
                            "nagi-writer",
                            "凪 静",
                            "静かに使える道具と、長い文章を読みやすく見せる方法について書いている。返事は、週の終わりにまとめて返す",
                            isFollowed = true,
                        ),
                        person("a-very-long-login-name-that-does-not-fit", "名前も長くて、1 行には収まらない人", "紹介"),
                    ),
                    nextPage = 2,
                ),
            )
    }
}
