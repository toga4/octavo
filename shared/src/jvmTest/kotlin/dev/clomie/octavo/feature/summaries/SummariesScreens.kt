package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.Direction
import dev.clomie.octavo.core.listing.Order
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.repository.Language
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositoryTraits
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Instant

class SummariesScreens {
    @Test
    fun owned() = render("summaries", owned)

    @Test
    fun light() = render("summaries-light", owned, darkTheme = false)

    @Test
    fun starred() =
        render(
            "summaries-stars",
            SummariesUiState(
                listOf(SummaryOrder.Starred, SummaryOrder.Updated, SummaryOrder.Stars),
                SummaryFilter(Order(SummaryOrder.Stars), words = "折り返す", language = NameChoice("Kotlin")),
                PagedList(owned.list!!.items.take(1), nextPage = null),
            ),
            owner = null,
        )

    @Test
    fun choosingKind() = render("summaries-kinds", owned) { tap("Type") }

    /** 数の少ない順に並べたときの、向きの名前 */
    @Test
    fun choosingOrder() =
        render(
            "summaries-orders",
            owned.copy(filter = owned.filter.copy(order = Order(SummaryOrder.Stars, Direction.Ascending))),
        ) { tap("Sort") }

    @Test
    fun choosingLanguage() =
        render(
            "summaries-languages",
            owned.copy(languages = Choices(listOf("Kotlin", "Go", "Shell").map(::NameChoice), isSearching = false)),
        ) { tap("Language") }

    @Test
    fun empty() =
        render(
            "summaries-empty",
            owned.copy(
                filter = owned.filter.copy(kind = SummaryKind.Archived),
                list = PagedList(emptyList(), nextPage = null),
            ),
        )

    private fun render(
        name: String,
        state: SummariesUiState,
        darkTheme: Boolean = true,
        owner: String? = "hana-k",
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        SummariesScreen(
            state,
            owner,
            hasPrivate = true,
            onPerform = {},
            onRefresh = {},
            onOpen = {},
            now = Instant.parse("2026-12-26T09:00:00Z"),
        )
    }

    private companion object {
        val Kotlin = Language("Kotlin", LabelColor.parse("A97BFF"))

        fun repository(
            name: String,
            description: String?,
            stars: Int,
            pushedAt: String,
            traits: RepositoryTraits = RepositoryTraits(),
            language: Language? = Kotlin,
        ) = RepositorySummary(
            RepositoryRef(name.substringBefore('/'), name.substringAfter('/')),
            description,
            traits,
            language,
            Popularity(stars, stars / 9),
            Instant.parse("${pushedAt}T09:00:00Z"),
        )

        val owned =
            SummariesUiState(
                listOf(SummaryOrder.Updated, SummaryOrder.Stars),
                list =
                    PagedList(
                        listOf(
                            repository("hana-k/wrap", "長い行を、単語の区切りで折り返す", 2_580, "2026-12-25"),
                            repository("hana-k/notes", null, 0, "2026-12-24", RepositoryTraits(isPrivate = true)),
                            repository(
                                "hana-k/dotfiles",
                                "端末の設定",
                                1,
                                "2026-12-20",
                                RepositoryTraits(isFork = true, source = "tanuki/dotfiles"),
                                Language("Shell", LabelColor.parse("89E051")),
                            ),
                            repository(
                                "hana-k/a-very-long-repository-name-that-does-not-fit-in-one-line",
                                "名前が長くても、ほかの項目を押し出さない。説明は 2 行までに収め、それより長いものは末尾を省く。続きは開いて読む",
                                12,
                                "2026-11-02",
                                language = null,
                            ),
                            repository("hana-k/old", "昔の道具", 40, "2024-01-01", RepositoryTraits(isArchived = true)),
                        ),
                        nextPage = 2,
                    ),
            )
    }
}
