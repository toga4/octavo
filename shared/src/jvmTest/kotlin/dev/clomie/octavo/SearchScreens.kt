package dev.clomie.octavo

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.FoundList
import dev.clomie.octavo.core.listing.FoundUiState
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.feature.people.PersonItem
import dev.clomie.octavo.feature.people.PersonRow
import dev.clomie.octavo.feature.pulls.PullItem
import dev.clomie.octavo.feature.pulls.PullRow
import dev.clomie.octavo.feature.pulls.PullStatus
import dev.clomie.octavo.feature.search.SearchKind
import dev.clomie.octavo.feature.search.SearchScreen
import dev.clomie.octavo.feature.search.SearchUiState
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SearchScreens {
    private val now = Instant.parse("2026-01-10T12:00:00Z")
    private val repository = RepositoryRef("toga4", "octavo")
    private val recent = listOf("is:open label:bug", "行番号", "長い行を折り返すか横に送るかを、画面ごとに選べるようにする author:hana-k")
    private val pulls =
        FoundUiState<PullItem, PullStatus>(
            PagedList(
                listOf(
                    item(repository, 42, "長い行の見せ方を選べるようにする", 3.hours, listOf(label("enhancement", "a2eeef"))),
                    item(
                        RepositoryRef("a-very-long-organization", "a-very-long-repository-name"),
                        1234,
                        "行番号の幅をそろえる",
                        2.days,
                    ),
                    item(RepositoryRef("nagi", "web"), 80, "行番号を押すと、行を選ぶ", 9.days, state = PullState.Merged),
                ),
                nextPage = null,
            ),
            details = mapOf("42" to PullStatus(866, 88, CheckSummary(listOf("lint"), running = 0, passed = 9))),
        )

    @Test
    fun recent() = render("search-recent", SearchUiState(recent = recent))

    @Test
    fun recentInRepository() = render("search-recent-repository", SearchUiState(repository, recent = recent))

    @Test
    fun pulls() = render("search-pulls", SearchUiState(words = "行番号")) { Pulls(pulls, ItemScope.GitHub) }

    @Test
    fun pullsInRepository() =
        render("search-pulls-repository", SearchUiState(repository, words = "行番号"), darkTheme = false) {
            val own =
                pulls.list
                    ?.items
                    .orEmpty()
                    .take(1)
            Pulls(pulls.copy(list = PagedList(own, nextPage = null)), ItemScope.Repository)
        }

    @Test
    fun people() =
        render("search-people", SearchUiState(words = "kinoha"), SearchKind.People) {
            val items =
                listOf(
                    PersonItem(Actor("tanuki", avatarUrl = null, isPerson = true), "たぬき", "木の葉を集める", isFollowed = true),
                    PersonItem(
                        Actor("kinoha", avatarUrl = null, isPerson = false),
                        "木の葉",
                        "葉の図鑑を作る",
                        isFollowed = false,
                    ),
                )
            FoundList(
                FoundUiState<PersonItem, Nothing>(PagedList(items, nextPage = null)),
                idOf = { it.actor.name },
                noun = "people",
                Glyph.People,
                onPerform = {},
            ) { person, _ -> PersonRow(person) }
        }

    @Test
    fun nothing() =
        render("search-nothing", SearchUiState(words = "行番号")) {
            Pulls(FoundUiState(PagedList(emptyList(), nextPage = null)), ItemScope.GitHub)
        }

    @Composable
    private fun Pulls(
        state: FoundUiState<PullItem, PullStatus>,
        scope: ItemScope,
    ) = FoundList(state, idOf = { it.id }, noun = "pull requests", Glyph.Open, onPerform = {}) { item, status ->
        PullRow(item, status, showAuthor = true, noteCount = 0, now, onClick = {}, scope)
    }

    private fun render(
        name: String,
        state: SearchUiState,
        kind: SearchKind = SearchKind.Pulls,
        darkTheme: Boolean = true,
        content: @Composable () -> Unit = {},
    ) = renderScreen(name, darkTheme) {
        SearchScreen(state, kind, onPerform = {}, onBack = {}) { _, _ -> content() }
    }

    private fun label(
        name: String,
        color: String,
    ) = Label(name, name, LabelColor.parse(color))

    private fun item(
        repository: RepositoryRef,
        number: Int,
        title: String,
        age: Duration,
        labels: List<Label> = emptyList(),
        state: PullState = PullState.Open,
    ) = PullItem(
        id = "$number",
        ref = PullRequestRef(repository.owner, repository.name, number),
        owner = Actor(repository.owner, avatarUrl = null, isPerson = true),
        title = title,
        state = state,
        author = Actor("hana-k", avatarUrl = null, isPerson = true),
        reviewers = emptyList(),
        unresolvedThreads = PartialCount(0),
        updatedAt = now - age,
        labels = labels,
    )
}
