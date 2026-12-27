package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.listing.FoundViewModel
import dev.clomie.octavo.core.listing.ItemKind
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.feature.history.FoundCommitsRoute
import dev.clomie.octavo.feature.issues.FoundIssues
import dev.clomie.octavo.feature.issues.FoundIssuesRoute
import dev.clomie.octavo.feature.people.FoundPeople
import dev.clomie.octavo.feature.people.FoundPeopleRoute
import dev.clomie.octavo.feature.pulls.FoundPulls
import dev.clomie.octavo.feature.pulls.FoundPullsRoute
import dev.clomie.octavo.feature.search.FoundCodeRoute
import dev.clomie.octavo.feature.search.SearchKind
import dev.clomie.octavo.feature.search.SearchRequest
import dev.clomie.octavo.feature.search.SearchRoute
import dev.clomie.octavo.feature.search.SearchViewModel
import dev.clomie.octavo.feature.summaries.FoundRepositoriesRoute

/** 検索の画面 */
@Composable
internal fun SearchEntry(
    route: Route.Search,
    container: AppContainer,
    navigator: Navigator,
) = SearchRoute(
    viewModel { SearchViewModel(route.repository, route.words, container.recentSearches, container.queryApi) },
    route.kind,
    onBack = navigator::back,
) { kind, request -> FoundEntry(kind, request, container, navigator) }

/** 種類ごとの、見つけたものの一覧。同じ型の ViewModel を、種類の名前で分ける */
@Composable
private fun FoundEntry(
    kind: SearchKind,
    request: SearchRequest,
    container: AppContainer,
    navigator: Navigator,
) {
    val scope = if (request.repository == null) ItemScope.GitHub else ItemScope.Repository
    when (kind) {
        SearchKind.Pulls -> {
            FoundPullsRoute(
                viewModel(key = kind.name) { FoundViewModel(FoundPulls(container.pullsApi)) },
                request.toQuery(ItemKind.Pull),
                scope,
                container.notes.state,
                navigator::open,
            )
        }

        SearchKind.Issues -> {
            FoundIssuesRoute(
                viewModel(key = kind.name) { FoundViewModel(FoundIssues(container.issuesApi)) },
                request.toQuery(ItemKind.Issue),
                scope,
                navigator::open,
            )
        }

        SearchKind.Code -> {
            FoundCodeRoute(
                viewModel(key = kind.name) { FoundViewModel(container.foundCode) },
                request.toCodeQuery(),
                hidesRepository = request.repository != null,
                onOpen = { file, hit ->
                    val place = CodePlace(file.repository, revision = null, file.path)
                    navigator.open(Route.File(place, file.commit, hit = hit))
                },
            )
        }

        SearchKind.Commits -> {
            FoundCommitsRoute(
                viewModel(key = kind.name) { FoundViewModel(container.foundCommits) },
                request.toCommitQuery(),
                hidesRepository = request.repository != null,
                onOpen = { navigator.open(Route.RepositoryCommit(it.repository, it.commit.sha)) },
            )
        }

        SearchKind.Repositories -> {
            FoundRepositoriesRoute(
                viewModel(key = kind.name) { FoundViewModel(container.foundRepositories) },
                request.words,
                onOpen = { navigator.open(Route.Repository(it)) },
            )
        }

        SearchKind.People -> {
            FoundPeopleRoute(
                viewModel(key = kind.name) { FoundViewModel(FoundPeople(container.crowdApi)) },
                request.words,
            )
        }
    }
}
