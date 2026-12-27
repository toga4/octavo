package dev.clomie.octavo.feature.history

import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.time.Instant

class HistoryScreens {
    @Test
    fun file() = render("history", state)

    @Test
    fun light() = render("history-light", state, darkTheme = false)

    /** タグの、根からの履歴 */
    @Test
    fun tag() = render("history-tag", state.copy(place = CodePlace(octavo, "v0.1.202"), isTag = true))

    /** 長い名前のブランチとパスを並べても、どちらも読める */
    @Test
    fun longNames() =
        render(
            "history-long-names",
            state.copy(
                place =
                    CodePlace(
                        octavo,
                        "feature/show-every-commit-that-changed-the-file",
                        "shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/LineWrap.kt",
                    ),
            ),
        )

    @Test
    fun empty() =
        render("history-empty", HistoryUiState(CodePlace(octavo, "main", "docs"), list = PagedList(emptyList(), null)))

    @Test
    fun failed() =
        render(
            "history-failed",
            HistoryUiState(CodePlace(octavo, "gone"), progress = Progress(error = "gone not found")),
        )

    private fun render(
        name: String,
        state: HistoryUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        HistoryScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpenRepository = {},
            onOpenCommit = {},
            onOpenCode = {},
            onShare = {},
            now = Instant.parse("2026-12-26T12:00:00Z"),
            zone = TimeZone.UTC,
        )
    }

    private companion object {
        val octavo = RepositoryRef("toga4", "octavo")
        val passed = CheckSummary(failed = emptyList(), running = 0, passed = 5)

        fun item(
            sha: String,
            title: String,
            time: String,
            author: String = "toga4",
            additions: Int = 24,
        ) = HistoryItem(
            sha,
            Commit(sha, title, Actor(author, null, isPerson = true), Instant.parse(time), additions, additions / 3),
        )

        val state =
            HistoryUiState(
                CodePlace(octavo, "main", "shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/LineWrap.kt"),
                defaultBranch = "main",
                list =
                    PagedList(
                        listOf(
                            item("7be20d1", "行の色とタップの処理を切り出す", "2026-12-26T11:52:00Z"),
                            item("c93f5a8", "長い行の見せ方を設定で選べるようにする", "2026-12-26T09:05:00Z"),
                            item(
                                "5d1e0aa",
                                "Merge branch 'main' into line-display",
                                "2026-12-25T23:10:00Z",
                                additions = 0,
                            ),
                            item(
                                "1d0e6b4",
                                "1 行に収まらないほど長い題名と、長い名前の作者と、大きな変更を並べる",
                                "2026-12-25T08:00:00Z",
                                "an-author-with-a-very-long-name",
                                additions = 12866,
                            ),
                            item("90aa13c", "チェックが多いコミット", "2026-12-20T18:21:00Z"),
                            item("0badc0d", "折り返した行の字下げをそろえる", "2025-11-03T02:45:00Z", "hana-k"),
                        ),
                        nextPage = 2,
                    ),
                checks =
                    mapOf(
                        "7be20d1" to passed.copy(running = 2),
                        "c93f5a8" to passed,
                        "1d0e6b4" to passed.copy(failed = listOf("lint")),
                        "90aa13c" to passed.copy(isPartial = true),
                        "0badc0d" to passed,
                    ),
            )
    }
}
