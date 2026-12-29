package dev.clomie.octavo.feature.repository

import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class RepositoryScreens {
    @Test
    fun pinned() =
        render("repository-pinned", RepositoryUiState(REF, HEAD, PinnedRepositories(listOf(REF))), darkTheme = true)

    @Test
    fun light() = render("repository-light", RepositoryUiState(REF, HEAD), darkTheme = false)

    /** 数が多くても、数の桁は増えない。幅に収まらないタブは、横に送って見る */
    @Test
    fun crowded() =
        render("repository-crowded", RepositoryUiState(REF, HEAD.copy(issues = 9_412, pulls = 1_208)), darkTheme = true)

    /** 見出しが読めなくても、タブの中身は使える */
    @Test
    fun failed() =
        render(
            "repository-failed",
            RepositoryUiState(
                RepositoryRef("hana-k", "a-very-long-repository-name-that-does-not-fit-in-the-header"),
                progress = Progress(error = "Could not resolve to a Repository"),
            ),
            darkTheme = true,
        )

    @Test
    fun missing() =
        render(
            "repository-missing",
            RepositoryUiState(RepositoryRef("tour", "welcome"), isMissing = true),
            darkTheme = true,
        )

    private fun render(
        name: String,
        state: RepositoryUiState,
        darkTheme: Boolean,
    ) = renderScreen(name, darkTheme) {
        RepositoryScreen(
            state,
            onRetry = {},
            onTogglePin = {},
            onBack = {},
            onSearch = {},
            onShare = {},
            onOpenInBrowser = {},
        ) { tab, _, _ -> Text(tab.name) }
    }

    private companion object {
        val REF = RepositoryRef("toga4", "octavo")
        val HEAD =
            RepositoryHead(
                REF,
                Actor("toga4", avatarUrl = null, isPerson = true),
                canWrite = true,
                issues = 4,
                pulls = 2,
            )
    }
}
