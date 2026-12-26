package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.core.timeline.TimelineViewModel
import dev.clomie.octavo.feature.diff.CommitRange
import dev.clomie.octavo.feature.diff.CommitsViewModel
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.recheck.RecheckRoute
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
        timelineViewModel =
            viewModel { TimelineViewModel(route.ref, container.timelineApi, container.displaySettings) },
        onBack = navigator::back,
        onOpenRepository = { navigator.openOrReturn(Route.Repository(route.ref.repository, RepositoryTab.Pulls)) },
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenChecks = { navigator.open(Route.Checks(route.ref)) },
        onOpenCommits = { navigator.open(Route.Diff(route.ref, showsCommits = true)) },
        onOpenItem = navigator::open,
        onOpenCode = { navigator.open(it.routeFrom(route.ref)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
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
    is Route.Commits -> DiffEntry(Route.Diff(route.ref, showsCommits = true), container, navigator)
    is Route.Commit -> DiffEntry(Route.Diff(route.ref, route.target, route.sha), container, navigator)
}

@Composable
private fun DiffEntry(
    route: Route.Diff,
    container: AppContainer,
    navigator: Navigator,
) {
    val initial =
        if (route.commit == null) DiffSubject.Pull(route.ref) else CommitRange(route.commit).subjectIn(route.ref)
    DiffRoute(
        pull = route.ref,
        commitsViewModel = viewModel { CommitsViewModel(route.ref, container.pullHistoryApi) },
        talkViewModel = viewModel { TalkViewModel(route.ref, container.talkApi, container.peopleApi) },
        viewModelOf = { subject -> diffViewModel(subject, route.target.takeIf { subject == initial }, container) },
        onBack = navigator::back,
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref)) },
        onOpenPage = { navigator.open(it, route.ref.repository) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        initialCommit = route.commit,
        startsWithCommits = route.showsCommits,
    )
}

@Composable
private fun RecheckEntry(
    route: Route.Recheck,
    container: AppContainer,
    navigator: Navigator,
) {
    RecheckRoute(
        viewModel =
            viewModel {
                RecheckViewModel(route.ref, container.pullHistoryApi, container.recheckApi, container.notes)
            },
        onBack = navigator::back,
        onOpenCommit = { sha, target -> navigator.open(Route.Diff(route.ref, target, sha)) },
        onOpenDiff = { navigator.open(Route.Diff(route.ref, it)) },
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
