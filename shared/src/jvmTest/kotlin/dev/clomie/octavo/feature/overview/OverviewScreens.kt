package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Site
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.repository.Language
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.core.repository.RepositoryTraits
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Instant

class OverviewScreens {
    @Test
    fun loaded() = render("overview-repository", state)

    @Test
    fun light() =
        render(
            "overview-repository-light",
            state.copy(overview = overview.starred(true)),
            darkTheme = false,
        )

    /** 後から埋めるものを、まだ読んでいない */
    @Test
    fun filling() = render("overview-repository-filling", state.copy(details = OverviewDetails()))

    /** 並べる行が、まだそろっていない */
    @Test
    fun opening() = render("overview-repository-opening", OverviewUiState(overview))

    /** 印と長い名前が多くても、行からはみ出さない */
    @Test
    fun crowded() =
        render(
            "overview-repository-crowded",
            state.copy(
                overview =
                    overview.copy(
                        release =
                            LatestRelease(
                                ReleaseRef(REF, "@nagi/a-very-long-package-name-in-a-monorepo@1.202.0-beta.1"),
                                Instant.parse("2026-12-26T08:00:00Z"),
                            ),
                        about =
                            overview.about.copy(
                                site = Site("a-very-long-host-name.example.com/with/a/long/path", ""),
                                traits =
                                    RepositoryTraits(
                                        isPrivate = true,
                                        isFork = true,
                                        isArchived = true,
                                        source = "nagi/a-very-long-repository-name-to-fork",
                                    ),
                            ),
                        attention = Attention(Popularity(stars = 138_619, forks = 19_608), 3_402, isStarred = true),
                        latest =
                            overview.latest?.copy(
                                title = "1 行に収まらない長い題名は、終わりを省いて、総数を右の端に残す",
                                author = Actor("a-very-long-login-name-of-an-author", null, isPerson = true),
                            ),
                    ),
                details =
                    details.copy(
                        checks = CheckSummary(listOf("lint"), 0, 3),
                        commits = 138_619,
                    ),
                credits = credits.copy(contributors = List(8) { actor("${'a' + it}") }),
            ),
        )

    /** 何も書いていない、空のリポジトリ */
    @Test
    fun empty() =
        render(
            "overview-repository-empty",
            OverviewUiState(Overview("R_1", About(), Attention(Popularity(0, 0), 0))),
        )

    @Test
    fun failed() =
        render("overview-repository-failed", OverviewUiState(progress = Progress(error = "Can't reach GitHub")))

    private fun render(
        name: String,
        state: OverviewUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        OverviewScreen(
            state,
            onRefresh = {},
            onStar = {},
            onOpenFile = { _, _ -> },
            onOpenHistory = {},
            onOpenBranches = {},
            onOpenRelease = {},
            holdFind = {},
            markdownActions(),
            now = Instant.parse("2026-12-26T09:00:00Z"),
        )
    }

    private val overview =
        Overview(
            "R_1",
            About(
                readMarkdown("<div>GitHub を手元で読み書きするための、自分用の Android アプリ</div>"),
                Site("octavo.example.com", "https://octavo.example.com"),
                listOf("kotlin", "android", "compose-multiplatform", "github", "code-review"),
            ),
            Attention(Popularity(stars = 128, forks = 14), watchers = 6),
            LanguageShare.of(
                listOf(
                    Language("Kotlin", LabelColor.parse("A97BFF")) to 3_654_809L,
                    Language("HTML", LabelColor.parse("E34C26")) to 682_047L,
                    Language("JavaScript", LabelColor.parse("F1E05A")) to 8_728L,
                    Language("Shell", LabelColor.parse("89E051")) to 1_509L,
                ),
                4_347_093L,
            ),
            LatestCommit(
                "C_1",
                CodePlace(REF, "main"),
                "c0ffee",
                "リポジトリの画面に、概要のタブを足す",
                actor("toga4"),
                Instant.parse("2026-12-26T06:00:00Z"),
            ),
            LatestRelease(ReleaseRef(REF, "v0.1.202"), Instant.parse("2026-12-26T08:00:00Z")),
        )

    private val details =
        OverviewDetails(
            CheckSummary(emptyList(), 0, 5),
            commits = 560,
            branches = 7,
            releases = 97,
        )

    private val credits =
        OverviewCredits(listOf("toga4", "hana-k", "tanuki", "nagi").map(::actor), License("MIT License", "LICENSE"))

    private val state =
        OverviewUiState(
            overview,
            details,
            credits,
            Document(
                "README.md",
                url = "https://github.com/toga4/octavo/blob/main/README.md",
                readMarkdown(
                    """<div class="markdown-heading"><h1>Octavo</h1><a class="anchor" href="#octavo"></a></div>
                    <p>GitHub を手元で読み書きするための、自分用の Android アプリ。</p>
                    <div class="markdown-heading"><h2>機能</h2><a class="anchor" href="#機能"></a></div>
                    <ul><li>PR の差分を読む</li><li><a href="https://example.com">コードを読む</a></li></ul>""",
                ),
            ),
        )

    private companion object {
        val REF = RepositoryRef("toga4", "octavo")

        fun actor(name: String) = Actor(name, avatarUrl = null, isPerson = true)
    }
}
