package dev.clomie.octavo.feature.pulls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.unhanded
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock
import kotlin.time.Instant

/** 検索で見つけた PR */
class FoundPulls(
    private val api: PullsApi,
) : FoundSource<PullItem, PullStatus> {
    override val detailChunk get() = PullsApi.STATUS_CHUNK

    override suspend fun find(
        query: String,
        after: String?,
    ) = api.page(query, after)

    override fun idOf(item: PullItem) = item.id

    override suspend fun details(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, PullStatus>) -> Unit,
    ) = api.statuses(ids, known, onRead)
}

@Composable
fun FoundPullsRoute(
    viewModel: FoundViewModel<PullItem, PullStatus>,
    query: String,
    scope: ItemScope,
    savedNotes: StateFlow<Notes>,
    onOpen: (PullRequestRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val notes by savedNotes.collectAsStateWithLifecycle()
    FoundRoute(viewModel, query, noun = "pull requests", Glyph.Open, modifier) { item, status ->
        val noteCount = notes.of(item.ref).unhanded().size
        PullRow(item, status, showAuthor = true, noteCount, now, onClick = { onOpen(item.ref) }, scope)
    }
}
