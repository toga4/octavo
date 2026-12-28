package dev.clomie.octavo.feature.projects

import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ProjectsScreens {
    @Test
    fun loaded() = render("projects", ProjectsUiState(list = PagedList(projects, nextPage = null)))

    @Test
    fun empty() = render("projects-empty", ProjectsUiState(isClosed = true, PagedList(emptyList(), nextPage = null)))

    private fun render(
        name: String,
        state: ProjectsUiState,
    ) = renderScreen(name) {
        ProjectsScreen(state, onChangeState = {}, onRefresh = {}, onReadMore = {}, onOpen = {}, now = now)
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val projects =
        listOf(
            ProjectSummary("a", ref(4), "差分の見せ方", "行番号と色を見直す", false, isPublic = true, 24, now - 3.hours),
            ProjectSummary("b", ref(2), "次に出す版", null, false, isPublic = false, 9, now - 2.days),
        )

    private fun ref(number: Int) = ProjectRef("toga4", isOrganization = false, number)
}
