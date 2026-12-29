package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.feature.code.CodeRoute
import dev.clomie.octavo.feature.code.CodeViewModel
import dev.clomie.octavo.feature.file.FileRoute
import dev.clomie.octavo.feature.file.FileStart
import dev.clomie.octavo.feature.file.FileViewModel
import dev.clomie.octavo.feature.file.LineEditViewModel
import dev.clomie.octavo.feature.history.HistoryRoute
import dev.clomie.octavo.feature.history.HistoryViewModel
import dev.clomie.octavo.feature.issues.NewIssueViewModel
import dev.clomie.octavo.feature.issues.RepositoryDraft
import dev.clomie.octavo.feature.issues.RepositoryIssuesRoute
import dev.clomie.octavo.feature.issues.RepositoryIssuesViewModel
import dev.clomie.octavo.feature.job.JobRoute
import dev.clomie.octavo.feature.job.JobViewModel
import dev.clomie.octavo.feature.overview.OverviewRoute
import dev.clomie.octavo.feature.overview.OverviewViewModel
import dev.clomie.octavo.feature.projects.ProjectPlace
import dev.clomie.octavo.feature.pulls.RepositoryPullsRoute
import dev.clomie.octavo.feature.pulls.RepositoryPullsViewModel
import dev.clomie.octavo.feature.release.ReleaseRoute
import dev.clomie.octavo.feature.release.ReleaseViewModel
import dev.clomie.octavo.feature.releases.ReleasesRoute
import dev.clomie.octavo.feature.releases.ReleasesViewModel
import dev.clomie.octavo.feature.repository.RepositoryRoute
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.repository.RepositoryViewModel
import dev.clomie.octavo.feature.run.RunRoute
import dev.clomie.octavo.feature.run.RunViewModel
import dev.clomie.octavo.feature.runs.DispatchViewModel
import dev.clomie.octavo.feature.runs.RunsRoute
import dev.clomie.octavo.feature.runs.RunsViewModel
import dev.clomie.octavo.feature.search.SearchKind

/** リポジトリの中の画面 */
@Composable
internal fun InRepositoryEntry(
    route: Route.InRepository,
    container: AppContainer,
    navigator: Navigator,
) = when (route) {
    is Route.Repository -> RepositoryEntry(route, container, navigator)
    is Route.RepositoryCommit -> CommitEntry(route, container, navigator)
    is Route.CommitChecks -> ChecksEntry(route, container, navigator)
    is Route.Comparison -> ComparisonEntry(route, container, navigator)
    is Route.NewPull -> NewPullEntry(route, container, navigator)
    is Route.File -> FileEntry(route, container, navigator)
    is Route.Branches -> BranchesEntry(route, container, navigator)
    is Route.History -> HistoryEntry(route, container, navigator)
    is Route.Release -> ReleaseEntry(route, container, navigator)
    is Route.Run -> RunEntry(route, container, navigator)
    is Route.Job -> JobEntry(route, container, navigator)
}

@Composable
private fun RepositoryEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) {
    RepositoryRoute(
        viewModel =
            viewModel { RepositoryViewModel(route.ref, container.repositoryApi, container.pinnedRepositories) },
        tab = route.tab,
        onBack = navigator::back,
        onSearch = { navigator.open(Route.Search(route.ref, it.searched)) },
        onShare = container.platform::share,
        onOpenInBrowser = container.platform::openInBrowser,
    ) { tab, head, holdFind ->
        when (tab) {
            RepositoryTab.Overview -> {
                OverviewTabEntry(route, container, navigator, holdFind)
            }

            RepositoryTab.Code -> {
                CodeTabEntry(route, container, navigator)
            }

            RepositoryTab.Issues -> {
                IssuesTabEntry(route, container, navigator)
            }

            RepositoryTab.Pulls -> {
                PullsTabEntry(route, container, navigator)
            }

            RepositoryTab.Actions -> {
                RunsRoute(
                    viewModel { RunsViewModel(route.ref, container.runsApi, container.actionsApi, route.runs) },
                    if (head?.canWrite == true) {
                        viewModel { DispatchViewModel(route.ref, container.dispatchApi, container.runsApi) }
                    } else {
                        null
                    },
                    onOpen = { navigator.open(Route.Run(it)) },
                )
            }

            RepositoryTab.Releases -> {
                ReleasesRoute(
                    viewModel {
                        ReleasesViewModel(
                            route.ref,
                            container.releasesApi,
                            container.releaseApi,
                            container.downloader,
                        )
                    },
                    onOpen = { navigator.open(Route.Release(it)) },
                    onOpenInBrowser = container.platform::openInBrowser,
                    onCopy = container.platform::copyText,
                    markdownRenderers = container.markdownRenderers,
                )
            }

            RepositoryTab.Projects -> {
                ProjectsEntry(ProjectPlace.Repository(route.ref), container, navigator)
            }

            RepositoryTab.Discussions -> {
                DiscussionsTabEntry(route, container, navigator)
            }
        }
    }
}

/** 検索を開いたときに、初めに見せる種類 */
private val RepositoryTab.searched: SearchKind
    get() =
        when (this) {
            RepositoryTab.Issues -> {
                SearchKind.Issues
            }

            RepositoryTab.Code -> {
                SearchKind.Code
            }

            RepositoryTab.Overview, RepositoryTab.Pulls, RepositoryTab.Actions, RepositoryTab.Releases,
            RepositoryTab.Projects, RepositoryTab.Discussions,
            -> {
                SearchKind.Pulls
            }
        }

@Composable
private fun OverviewTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
    holdFind: @Composable (FindControl) -> Unit,
) = OverviewRoute(
    viewModel { OverviewViewModel(route.ref, container.overviewApi, container.documentApi) },
    onOpenFile = { place, commit -> navigator.open(Route.File(place, commit)) },
    onOpenHistory = { navigator.open(Route.History(it)) },
    onOpenBranches = { navigator.open(Route.Branches(route.ref)) },
    onOpenRelease = { navigator.open(Route.Release(it)) },
    onCopy = container.platform::copyText,
    holdFind = holdFind,
    markdownRenderers = container.markdownRenderers,
    initialHeading = route.heading,
)

@Composable
private fun CodeTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) = CodeRoute(
    viewModel {
        CodeViewModel(route.ref, container.codeApi, container.refApi, route.target)
    },
    onOpenFile = { path, revision, commit ->
        navigator.open(Route.File(CodePlace(route.ref, revision, path), commit))
    },
    onOpenSubmodule = { navigator.open(GitHubLink.Folder(it)) },
    onOpenHistory = { path, revision -> navigator.open(Route.History(CodePlace(route.ref, revision, path))) },
)

@Composable
private fun FileEntry(
    route: Route.File,
    container: AppContainer,
    navigator: Navigator,
) {
    FileRoute(
        viewModel =
            viewModel {
                FileViewModel(
                    FileStart(
                        route.place,
                        route.commit,
                        route.lines,
                        route.isBlame,
                        route.line,
                        route.name,
                        route.hit,
                    ),
                    container.fileApi,
                    container.blameApi,
                    container.usageApi,
                    container.documentApi,
                    container.displaySettings,
                )
            },
        editViewModel = viewModel { LineEditViewModel(container.commitApi, container.editDrafts) },
        onBack = navigator::back,
        onOpenRepository = {
            navigator.openOrReturn(Route.Repository(route.place.repository, tab = RepositoryTab.Code))
        },
        onOpenFolder = navigator::replaceWithFolder,
        onOpenNext = { navigator.open(Route.File(it.place, it.commit, it.lines, it.isBlame, it.line, it.name)) },
        onOpenCommit = { repository, sha -> navigator.open(Route.RepositoryCommit(repository, sha)) },
        onOpenHistory = { navigator.open(Route.History(it)) },
        onCreatePull = { base, head -> navigator.open(Route.NewPull(route.place.repository, base, head)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        initialHeading = route.heading,
    )
}

@Composable
private fun HistoryEntry(
    route: Route.History,
    container: AppContainer,
    navigator: Navigator,
) {
    val repository = route.place.repository
    HistoryRoute(
        viewModel = viewModel { HistoryViewModel(route.place, container.historyApi, container.refApi) },
        onBack = navigator::back,
        onOpenRepository = { navigator.openOrReturn(Route.Repository(repository, tab = RepositoryTab.Code)) },
        onOpenCommit = { navigator.open(Route.RepositoryCommit(repository, it)) },
        onOpenCode = { place ->
            // 根でなければ、ファイルかフォルダーかを、開いてから確かめる
            navigator.open(if (place.path.isEmpty()) GitHubLink.Folder(place) else GitHubLink.File(place))
        },
        onShare = container.platform::share,
    )
}

/** Issues・PRs・Discussions のタブの一覧を、初めに絞る条件 */
internal val Route.Repository.filter get() = ItemFilter(labels = listOfNotNull(pressed?.label))

@Composable
private fun IssuesTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) = RepositoryIssuesRoute(
    viewModel { RepositoryIssuesViewModel(route.ref, container.issuesApi, container.itemFilterApi, route.filter) },
    viewModel {
        NewIssueViewModel(
            container.newIssueApi,
            container.peopleApi,
            RepositoryDraft(route.ref, container.repositoryDrafts),
        )
    },
    onOpen = navigator::open,
)

@Composable
private fun PullsTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) = RepositoryPullsRoute(
    viewModel {
        RepositoryPullsViewModel(
            route.ref,
            container.pullsApi,
            container.itemFilterApi,
            container.notes,
            route.filter,
        )
    },
    onOpen = navigator::open,
    onCreate = { navigator.open(Route.NewPull(route.ref)) },
)

@Composable
private fun ReleaseEntry(
    route: Route.Release,
    container: AppContainer,
    navigator: Navigator,
) {
    ReleaseRoute(
        viewModel =
            viewModel {
                ReleaseViewModel(route.ref, container.releaseApi, container.releaseChangesApi, container.downloader)
            },
        onBack = navigator::back,
        onOpenRepository = {
            navigator.openOrReturn(Route.Repository(route.ref.repository, tab = RepositoryTab.Releases))
        },
        onOpenCommit = { navigator.open(Route.RepositoryCommit(route.ref.repository, it)) },
        onOpenChanges = { previous -> navigator.open(Route.Comparison(route.ref.repository, previous, route.ref.tag)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
private fun RunEntry(
    route: Route.Run,
    container: AppContainer,
    navigator: Navigator,
) {
    RunRoute(
        viewModel =
            viewModel {
                RunViewModel(
                    route.ref,
                    container.runApi,
                    container.actionsApi,
                    container.downloader,
                    container.checksApi,
                    container.displaySettings,
                    route.attempt,
                )
            },
        onBack = navigator::back,
        onOpen = navigator::open,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
    )
}

@Composable
private fun JobEntry(
    route: Route.Job,
    container: AppContainer,
    navigator: Navigator,
) {
    JobRoute(
        viewModel =
            viewModel {
                JobViewModel(route.ref, container.jobApi, container.actionsApi, container.displaySettings)
            },
        onBack = navigator::back,
        onOpenRun = { navigator.openOrReturn(Route.Run(it)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
    )
}
