package dev.clomie.octavo.feature.people

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel

/** 検索で見つけた利用者と organization */
class FoundPeople(
    private val api: CrowdApi,
) : FoundSource<PersonItem, Nothing> {
    override suspend fun find(
        query: String,
        after: String?,
    ) = api.search(query, after)

    override fun idOf(item: PersonItem) = item.actor.name
}

@Composable
fun FoundPeopleRoute(
    viewModel: FoundViewModel<PersonItem, Nothing>,
    query: String,
    modifier: Modifier = Modifier,
) = FoundRoute(viewModel, query, noun = "people", Glyph.People, modifier) { person, _ -> PersonRow(person) }
