package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.feature.checks.ChecksRoute
import dev.clomie.octavo.feature.checks.ChecksViewModel
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.recheck.RecheckRoute
import dev.clomie.octavo.feature.recheck.RecheckTab
import dev.clomie.octavo.feature.recheck.RecheckViewModel
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.review.ReviewRoute
import dev.clomie.octavo.feature.review.ReviewViewModel

@Composable
internal fun PullEntry(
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
        onOpenRepository = { navigator.openRepository(route.ref.repository, RepositoryTab.Pulls) },
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenChecks = { navigator.open(Route.Checks(route.ref)) },
        onOpenCommits = { navigator.open(Route.Recheck(route.ref)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

/** PR の概要から開く、同じ PR の画面 */
@Composable
internal fun InPullEntry(
    route: Route.InPull,
    container: AppContainer,
    navigator: Navigator,
) = when (route) {
    is Route.Diff -> DiffEntry(route, container, navigator)
    is Route.Review -> ReviewEntry(route, container, navigator)
    is Route.Talk -> PullEntry(Route.Pull(route.ref), container, navigator)
    is Route.Checks -> ChecksEntry(route, container, navigator)
    is Route.Recheck -> RecheckEntry(route, container, navigator)
    is Route.Commit -> CommitEntry(route, container, navigator)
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
