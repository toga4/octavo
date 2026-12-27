package dev.clomie.octavo.feature.summaries

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.SearchTarget
import dev.clomie.octavo.core.github.searchPage
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositorySummaryNode
import dev.clomie.octavo.core.repository.RepositorySummaryRow
import kotlin.time.Clock
import kotlin.time.Instant

/** 検索で見つけたリポジトリ */
class FoundRepositories(
    private val gitHub: GitHubClient,
) : FoundSource<RepositorySummary, Nothing> {
    override suspend fun find(
        query: String,
        after: String?,
    ) = gitHub.searchPage<RepositorySummaryNode>(query, FIELDS, after, SearchTarget.Repositories).map { it.toSummary() }

    override fun idOf(item: RepositorySummary) = "${item.ref}"

    internal companion object {
        const val FIELDS = "... on Repository { ${RepositorySummaryNode.FIELDS} }"
    }
}

@Composable
fun FoundRepositoriesRoute(
    viewModel: FoundViewModel<RepositorySummary, Nothing>,
    query: String,
    onOpen: (RepositoryRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = FoundRoute(viewModel, query, noun = "repositories", Glyph.Repository, modifier) { repository, _ ->
    RepositorySummaryRow(repository, owner = null, now, onClick = { onOpen(repository.ref) })
}
