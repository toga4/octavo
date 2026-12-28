package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.repository.Language
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositoryTraits
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Instant

class ProfileScreens {
    @Test
    fun user() = render("profile", state)

    @Test
    fun light() = render("profile-light", state, darkTheme = false)

    @Test
    fun followed() = render("profile-followed", state.copy(profile = state.profile?.copy(isFollowed = true)))

    /** 何も書いていない利用者 */
    @Test
    fun plain() =
        render(
            "profile-plain",
            ProfileUiState(
                "tanuki",
                Profile(
                    "U_1",
                    Actor("tanuki", avatarUrl = null, isPerson = true),
                    name = null,
                    About(),
                    Crowd.Follows(0, 0),
                    organizations = emptyList(),
                    Showcase(isPinned = false, emptyList()),
                ),
            ),
        )

    @Test
    fun organization() =
        render(
            "profile-organization",
            ProfileUiState(
                "nagi",
                Profile(
                    "U_1",
                    Actor("nagi", avatarUrl = null, isPerson = false, hasPage = true),
                    "Nagi",
                    About(
                        bio = readMarkdown("<div>静かに使える道具を作る</div>"),
                        location = "Japan",
                        links = listOf(ProfileLink("nagi.example.com", ""), ProfileLink.mail("hello@example.com")),
                        isVerified = true,
                    ),
                    Crowd.Members(24),
                    organizations = emptyList(),
                    Showcase(
                        isPinned = false,
                        state.profile!!
                            .showcase.items
                            .take(2),
                    ),
                    Counts(repositories = 577),
                ),
            ),
        )

    /** 最初の画面に置く、自分のページ */
    @Test
    fun own() = render("profile-own", state.copy(profile = state.profile?.copy(isViewer = true)), isOwn = true)

    @Test
    fun missing() = render("profile-missing", ProfileUiState("tour", isMissing = true))

    @Test
    fun failed() = render("profile-failed", ProfileUiState("hana-k", progress = Progress(error = "通信に失敗した")))

    private fun render(
        name: String,
        state: ProfileUiState,
        darkTheme: Boolean = true,
        isOwn: Boolean = false,
    ) = renderScreen(name, darkTheme) {
        ProfileScreen(
            state,
            onRefresh = {},
            onFollow = {},
            onBack = {}.takeUnless { isOwn },
            home = HomeActions(onSearch = {}, onOpenSettings = {}).takeIf { isOwn },
            onOpenRepository = {},
            onOpenInBrowser = {},
            onShare = {},
            markdownActions(),
            now = NOW,
        ) { tab, _ -> Text(tab.name) }
    }

    private companion object {
        val NOW = Instant.parse("2026-12-26T09:00:00Z")
        val Kotlin = Language("Kotlin", LabelColor.parse("A97BFF"))
        val Shell = Language("Shell", LabelColor.parse("89E051"))

        fun repository(
            name: String,
            description: String?,
            traits: RepositoryTraits = RepositoryTraits(),
            language: Language? = Kotlin,
            popularity: Popularity = Popularity(stars = 12, forks = 1),
            pushedAt: String = "2026-12-25T09:00:00Z",
        ) = ShowcaseItem.Repository(
            RepositorySummary(
                RepositoryRef(name.substringBefore('/'), name.substringAfter('/')),
                description,
                traits,
                language,
                popularity,
                Instant.parse(pushedAt),
            ),
        )

        val state =
            ProfileUiState(
                "hana-k",
                Profile(
                    "U_1",
                    Actor("hana-k", avatarUrl = null, isPerson = true),
                    "花田 花",
                    About(
                        pronouns = "she/her",
                        status = ProfileStatus(readMarkdown("<div>🌴</div>"), "1 月 4 日まで休暇", isBusy = true),
                        bio =
                            readMarkdown(
                                "<div>差分を読みやすくする道具を作っています。" +
                                    "<a class=\"user-mention\" href=\"https://github.com/nagi\">@nagi</a> の中の人</div>",
                            ),
                        company = readMarkdown("<div><a href=\"https://github.com/nagi\">@nagi</a></div>"),
                        location = "札幌",
                        links =
                            listOf(
                                ProfileLink("hana.example.com", "https://hana.example.com"),
                                ProfileLink("X @hana", "https://x.com/hana"),
                                ProfileLink("Mastodon @hana@social.example.com", "https://social.example.com/@hana"),
                            ),
                    ),
                    Crowd.Follows(1_280, 32),
                    organizations =
                        listOf("nagi", "octavo").map { Actor(it, avatarUrl = null, isPerson = false, hasPage = true) },
                    Showcase(
                        isPinned = true,
                        listOf(
                            repository(
                                "hana-k/wrap",
                                "長い行を、単語の区切りで折り返す小さなライブラリ。全角と半角の幅を分けて数える",
                                popularity = Popularity(stars = 2_580, forks = 148),
                            ),
                            repository("nagi/web", "Nagi の画面", RepositoryTraits(isPrivate = true)),
                            repository(
                                "hana-k/dotfiles",
                                description = null,
                                RepositoryTraits(isFork = true, source = "tanuki/dotfiles"),
                                Shell,
                                Popularity(stars = 0, forks = 0),
                            ),
                            ShowcaseItem.Gist(
                                "measure.kts",
                                "折り返しの速さを測る",
                                Kotlin,
                                stars = 3,
                                Instant.parse("2026-11-01T09:00:00Z"),
                                "",
                            ),
                        ),
                    ),
                    Counts(repositories = 44, stars = 168),
                ),
                readme =
                    ProfileReadme(
                        Document(
                            "README.md",
                            url = "https://github.com/toga4/octavo/blob/main/README.md",
                            readMarkdown(
                                """<div class="markdown-heading"><h3>こんにちは 👋</h3>""" +
                                    """<a class="anchor" href="#こんにちは-"></a></div>""" +
                                    "<p>読みやすい差分について書いています。</p>" +
                                    "<ul><li>最近の文章: <a href=\"https://hana.example.com\">行の折り返し</a></li></ul>",
                            ),
                        ),
                        url = "",
                        label = "hana-k/README.md",
                    ),
                email = "hana@example.com",
            )
    }
}
