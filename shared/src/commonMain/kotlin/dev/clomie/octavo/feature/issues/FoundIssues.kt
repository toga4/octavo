package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel
import dev.clomie.octavo.core.listing.ItemScope
import kotlin.time.Clock
import kotlin.time.Instant

/** 検索で見つけた Issue */
class FoundIssues(
    private val api: IssuesApi,
) : FoundSource<IssueItem, IssueStatus> {
    override val detailChunk get() = IssuesApi.STATUS_CHUNK

    override suspend fun find(
        query: String,
        after: String?,
    ) = api.page(query, after)

    override fun idOf(item: IssueItem) = item.id

    override suspend fun details(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, IssueStatus>) -> Unit,
    ) = onRead(api.statuses(ids))
}

@Composable
fun FoundIssuesRoute(
    viewModel: FoundViewModel<IssueItem, IssueStatus>,
    query: String,
    scope: ItemScope,
    onOpen: (IssueRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = FoundRoute(viewModel, query, noun = "issues", Glyph.Issue, modifier) { item, status ->
    IssueRow(item, status, now, onClick = { onOpen(item.ref) }, scope)
}
