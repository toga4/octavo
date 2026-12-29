package dev.clomie.octavo.feature.repositories

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.SectionBar
import dev.clomie.octavo.core.design.SectionItem
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RepositoriesScreens {
    @Test
    fun loaded() = render("repositories", state)

    @Test
    fun light() = render("repositories-light", state, darkTheme = false)

    /** ブランチ・CI・版・数は、名前より後に読む */
    @Test
    fun beforeStatuses() = render("repositories-listed", state.copy(statuses = emptyMap()))

    /** チェックの続きを読み終えるまで、CI の結果を成功の色にしない */
    @Test
    fun beforeRestOfChecks() =
        render(
            "repositories-checking",
            state.copy(
                statuses =
                    state.statuses.mapValues { (_, status) ->
                        status.copy(checks = status.checks.copy(isPartial = true))
                    },
            ),
        )

    @Test
    fun empty() = render("repositories-empty", RepositoriesUiState(items = emptyList()))

    @Test
    fun loading() = render("repositories-loading", RepositoriesUiState(progress = Progress(isLoading = true)))

    /** デザインと見比べられるように、下のタブも付けて描く */
    private fun render(
        name: String,
        state: RepositoriesUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        Column {
            RepositoriesScreen(
                state,
                onRefresh = {},
                onShow = {},
                onOpen = {},
                home = HomeActions(onSearch = {}, onOpenSettings = {}),
                Modifier.weight(1f),
                now = NOW,
            )
            SectionBar(
                listOf(
                    SectionItem(0, "PR", Glyph.Open),
                    SectionItem(1, "Issue", Glyph.Issue),
                    SectionItem(2, "Repositories", Glyph.Repository),
                ),
                selected = 2,
                onSelect = {},
            )
        }
    }

    private val state: RepositoriesUiState
        get() {
            val passed = CheckSummary(emptyList(), running = 0, passed = 5)
            val failed = CheckSummary(listOf("lint"), running = 0, passed = 5)
            val running = CheckSummary(emptyList(), running = 1, passed = 5)
            val none = CheckSummary(emptyList(), running = 0, passed = 0)
            val rows =
                listOf(
                    item("toga4", "octavo", 4.minutes) to RepositoryStatus("main", passed, "v0.1.202", 2, 12),
                    item("nagi", "api", 1.hours) to RepositoryStatus("main", failed, "v2.41.0", 7, 38),
                    item("nagi", "web", 2.hours) to RepositoryStatus("main", passed, "v2.40.3", 5, 21),
                    item("nagi", "infra", 1.days) to RepositoryStatus("main", running, null, 1, 4),
                    item("nagi", "design-tokens", 3.days) to
                        RepositoryStatus(
                            "release/very-long-branch-name-for-the-next-major-version",
                            passed,
                            "design-tokens-v1.8.0-beta.12",
                            120,
                            1034,
                        ),
                    item("toga4", "dotfiles", 14.days) to RepositoryStatus("main", none, null, 0, 0),
                    item("toga4", "empty", 30.days) to RepositoryStatus(null, none, null, 0, 0),
                )
            return RepositoriesUiState(
                rows.map { it.first },
                rows.associate { (item, status) -> item.id to status },
                PinnedRepositories(listOf(RepositoryRef("nagi", "api"), RepositoryRef("toga4", "octavo"))),
            )
        }

    private fun item(
        owner: String,
        name: String,
        age: Duration,
    ) = RepositoryItem(
        "$owner/$name",
        RepositoryRef(owner, name),
        Actor(owner, avatarUrl = null, isPerson = owner == "toga4"),
        isPrivate = owner == "nagi",
        pushedAt = NOW - age,
    )

    private companion object {
        val NOW = Instant.parse("2026-01-10T00:00:00Z")
    }
}
