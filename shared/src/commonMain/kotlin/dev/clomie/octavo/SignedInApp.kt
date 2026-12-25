package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.feature.checks.ChecksRoute
import dev.clomie.octavo.feature.checks.ChecksViewModel
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.issue.IssueRoute
import dev.clomie.octavo.feature.issue.IssueViewModel
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.recheck.RecheckRoute
import dev.clomie.octavo.feature.recheck.RecheckTab
import dev.clomie.octavo.feature.recheck.RecheckViewModel
import dev.clomie.octavo.feature.review.ReviewRoute
import dev.clomie.octavo.feature.review.ReviewViewModel
import dev.clomie.octavo.feature.settings.SettingsRoute
import dev.clomie.octavo.feature.settings.SettingsViewModel
import dev.clomie.octavo.feature.talk.TalkRoute
import dev.clomie.octavo.feature.talk.TalkViewModel

/** ログインした後の画面 */
@Composable
internal fun SignedInApp(container: AppContainer) {
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Home)
    val navigator = remember(backStack, container) { Navigator(backStack, container.platform::openInBrowser) }
    LaunchedEffect(container, navigator) {
        container.links.collect(navigator::open)
    }
    ScreenNavDisplay(
        backStack = backStack,
        onBack = navigator::back,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
    ) { key ->
        when (val route = key as Route) {
            Route.Home -> Home(container, navigator::open, onOpenSettings = { navigator.open(Route.Settings) })
            is Route.Pull -> PullEntry(route, container, navigator)
            is Route.Diff -> DiffEntry(route, container, navigator)
            is Route.Review -> ReviewEntry(route, container, navigator)
            is Route.Talk -> TalkEntry(route, container, navigator)
            is Route.Checks -> ChecksEntry(route, container, navigator)
            is Route.Recheck -> RecheckEntry(route, container, navigator)
            is Route.Commit -> CommitEntry(route, container, navigator)
            is Route.Issue -> IssueEntry(route, container, navigator)
            Route.Settings -> SettingsEntry(container, navigator)
        }
    }
}

/** 画面を重ねる・戻る操作 */
private class Navigator(
    private val backStack: MutableList<NavKey>,
    private val onOpenInBrowser: (String) -> Unit,
) {
    fun back() {
        backStack.removeLastOrNull()
    }

    /** 同じ画面を続けて重ねない */
    fun open(route: Route) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }

    fun open(ref: ItemRef) =
        when (ref) {
            is PullRequestRef -> open(Route.Pull(ref))
            is IssueRef -> open(Route.Issue(ref))
        }

    fun open(link: GitHubLink) =
        when (link) {
            is GitHubLink.Pull -> open(Route.Pull(link.ref))
            is GitHubLink.Diff -> openInPull(Route.Diff(link.ref))
            is GitHubLink.Checks -> openInPull(Route.Checks(link.ref))
            is GitHubLink.Commits -> openInPull(Route.Recheck(link.ref))
            is GitHubLink.Commit -> openInPull(Route.Commit(link.ref, link.sha))
            is GitHubLink.Issue -> open(Route.Issue(link.ref))
            is GitHubLink.Unsupported -> onOpenInBrowser(link.url)
        }

    /** PR の中の画面を開く。戻ると、同じ PR の概要が出るようにする */
    fun openInPull(page: Route.InPull) {
        val current = backStack.lastOrNull()
        if (current is Route.InPull && current.covers(page)) return
        open(Route.Pull(page.ref))
        open(page)
    }
}

@Composable
private fun PullEntry(
    route: Route.Pull,
    container: AppContainer,
    navigator: Navigator,
) {
    PullRoute(
        viewModel =
            viewModel {
                PullViewModel(
                    route.ref,
                    container.pullApi,
                    container.reviewerApi,
                    container.labelApi,
                    container.notes,
                    container.peopleApi,
                )
            },
        onBack = navigator::back,
        onOpenDiff = { navigator.openInPull(Route.Diff(route.ref)) },
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenTalk = { navigator.open(Route.Talk(route.ref)) },
        onOpenChecks = { navigator.open(Route.Checks(route.ref)) },
        onOpenCommits = { navigator.open(Route.Recheck(route.ref)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
private fun DiffEntry(
    route: Route.Diff,
    container: AppContainer,
    navigator: Navigator,
) {
    DiffRoute(
        viewModel =
            viewModel {
                DiffViewModel(
                    ref = route.ref,
                    api = container.diffApi,
                    checksApi = container.checksApi,
                    settings = container.displaySettings,
                    notes = container.notes,
                    peopleApi = container.peopleApi,
                    initialTarget = route.target,
                )
            },
        onBack = navigator::back,
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref, RecheckTab.Notes)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
    )
}

@Composable
private fun RecheckEntry(
    route: Route.Recheck,
    container: AppContainer,
    navigator: Navigator,
) {
    RecheckRoute(
        viewModel = viewModel { RecheckViewModel(route.ref, container.recheckApi, container.notes) },
        onBack = navigator::back,
        onOpenCommit = { sha, target -> navigator.open(Route.Commit(route.ref, sha, target)) },
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onCopy = container.platform::copyText,
        initialTab = route.tab,
    )
}

@Composable
private fun CommitEntry(
    route: Route.Commit,
    container: AppContainer,
    navigator: Navigator,
) {
    DiffRoute(
        viewModel =
            viewModel {
                DiffViewModel(
                    ref = route.ref,
                    api = container.diffApi,
                    checksApi = container.checksApi,
                    settings = container.displaySettings,
                    notes = container.notes,
                    peopleApi = container.peopleApi,
                    commit = route.sha,
                    initialTarget = route.target,
                )
            },
        onBack = navigator::back,
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref, RecheckTab.Notes)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
    )
}

@Composable
private fun ReviewEntry(
    route: Route.Review,
    container: AppContainer,
    navigator: Navigator,
) {
    ReviewRoute(
        viewModel =
            viewModel {
                ReviewViewModel(
                    route.ref,
                    route.commit,
                    container.reviewApi,
                    container.notes,
                    container.reviewDrafts,
                    container.peopleApi,
                )
            },
        onClose = navigator::back,
    )
}

@Composable
private fun TalkEntry(
    route: Route.Talk,
    container: AppContainer,
    navigator: Navigator,
) {
    TalkRoute(
        viewModel = viewModel { TalkViewModel(route.ref, container.talkApi, container.peopleApi) },
        onBack = navigator::back,
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
private fun ChecksEntry(
    route: Route.Checks,
    container: AppContainer,
    navigator: Navigator,
) {
    ChecksRoute(
        viewModel = viewModel { ChecksViewModel(route.ref, container.checksApi, container.notes) },
        onBack = navigator::back,
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
    )
}

@Composable
private fun IssueEntry(
    route: Route.Issue,
    container: AppContainer,
    navigator: Navigator,
) {
    IssueRoute(
        viewModel =
            viewModel {
                IssueViewModel(
                    route.ref,
                    container.issueApi,
                    container.assigneeApi,
                    container.labelApi,
                    container.peopleApi,
                )
            },
        onBack = navigator::back,
        onOpen = navigator::open,
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
private fun SettingsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    SettingsRoute(
        viewModel =
            viewModel {
                SettingsViewModel(container.session, container.displaySettings, container.platform::opensGitHubLinks)
            },
        onBack = navigator::back,
        onOpenLinkSettings = container.platform::openLinkSettings,
        onOpenOrganizationAccess = { container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL) },
    )
}
