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
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.feature.checks.ChecksRoute
import dev.clomie.octavo.feature.checks.ChecksViewModel
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.issue.IssueRoute
import dev.clomie.octavo.feature.issue.IssueViewModel
import dev.clomie.octavo.feature.job.JobRoute
import dev.clomie.octavo.feature.job.JobViewModel
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.recheck.RecheckRoute
import dev.clomie.octavo.feature.recheck.RecheckTab
import dev.clomie.octavo.feature.recheck.RecheckViewModel
import dev.clomie.octavo.feature.review.ReviewRoute
import dev.clomie.octavo.feature.review.ReviewViewModel
import dev.clomie.octavo.feature.run.RunPage
import dev.clomie.octavo.feature.run.RunRoute
import dev.clomie.octavo.feature.run.RunViewModel
import dev.clomie.octavo.feature.settings.SettingsRoute
import dev.clomie.octavo.feature.settings.SettingsViewModel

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
            is Route.Talk -> PullEntry(Route.Pull(route.ref), container, navigator)
            is Route.Checks -> ChecksEntry(route, container, navigator)
            is Route.Recheck -> RecheckEntry(route, container, navigator)
            is Route.Commit -> CommitEntry(route, container, navigator)
            is Route.Issue -> IssueEntry(route, container, navigator)
            is Route.Run -> RunEntry(route, container, navigator)
            is Route.Job -> JobEntry(route, container, navigator)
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
            is GitHubLink.Run -> open(Route.Run(link.ref, link.attempt))
            is GitHubLink.Job -> openJob(link.ref)
            is GitHubLink.Unsupported -> onOpenInBrowser(link.url)
        }

    fun open(page: RunPage) =
        when (page) {
            is RunPage.JobLog -> open(Route.Job(page.ref))
            is RunPage.Pull -> open(page.ref)
            is RunPage.Commit -> openInPull(Route.Commit(page.pull, page.sha))
            is RunPage.Diff -> openInPull(Route.Diff(page.pull, page.position))
            is RunPage.Web -> onOpenInBrowser(page.url)
        }

    /** ジョブを開く。戻ると、同じ実行の画面が出るようにする */
    private fun openJob(ref: JobRef) {
        open(Route.Run(ref.run))
        open(Route.Job(ref))
    }

    /** ジョブの画面から、それを含む実行の画面へ移る。実行の画面から開いていたら、そこへ戻る */
    fun openRunOfJob(ref: RunRef) {
        val before = backStack.getOrNull(backStack.lastIndex - 1)
        if (before is Route.Run && before.ref == ref) back() else open(Route.Run(ref))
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
                )
            },
        talkViewModel = viewModel { TalkViewModel(route.ref, container.talkApi, container.peopleApi) },
        onBack = navigator::back,
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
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
        talkViewModel = viewModel { TalkViewModel(route.ref, container.talkApi, container.peopleApi) },
        onBack = navigator::back,
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref, RecheckTab.Notes)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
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
        talkViewModel = viewModel { TalkViewModel(route.ref, container.talkApi, container.peopleApi) },
        onBack = navigator::back,
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref, RecheckTab.Notes)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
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
private fun ChecksEntry(
    route: Route.Checks,
    container: AppContainer,
    navigator: Navigator,
) {
    ChecksRoute(
        viewModel =
            viewModel { ChecksViewModel(route.ref, container.checksApi, container.actionsApi, container.notes) },
        onBack = navigator::back,
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onOpenJob = { navigator.open(Route.Job(it)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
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
                    container.causeApi,
                    container.checksApi,
                    route.attempt,
                )
            },
        onBack = navigator::back,
        onOpen = navigator::open,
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
        viewModel = viewModel { JobViewModel(route.ref, container.jobApi, container.actionsApi) },
        onBack = navigator::back,
        onOpenRun = navigator::openRunOfJob,
        onOpenInBrowser = container.platform::openInBrowser,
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
                    container.originalApi,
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
