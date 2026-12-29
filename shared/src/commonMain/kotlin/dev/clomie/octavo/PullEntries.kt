package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.talk.TalkViewModel
import dev.clomie.octavo.core.timeline.LinkedEventViewModel
import dev.clomie.octavo.core.timeline.ResolveEvent
import dev.clomie.octavo.core.timeline.TimelineViewModel
import dev.clomie.octavo.feature.diff.CommitsViewModel
import dev.clomie.octavo.feature.diff.DiffPanelState
import dev.clomie.octavo.feature.diff.DiffPanels
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.rememberDiffPanelState
import dev.clomie.octavo.feature.pull.DiffTab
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
    val panels = rememberDiffPanelState()
    val anchor = rememberAnchorState(route.view.anchor)
    anchor.ResolveEvent(viewModel { LinkedEventViewModel(route.ref, container.timelineApi) })
    PullRoute(
        viewModel =
            viewModel {
                PullViewModel(
                    route.ref,
                    container.pullApi,
                    container.pullChoiceApis,
                )
            },
        talkViewModel = talkViewModel(route.ref, container),
        timelineViewModel =
            viewModel { TimelineViewModel(route.ref, container.timelineApi, container.displaySettings) },
        onBack = navigator::back,
        onOpenRepository = {
            navigator.openOrReturn(Route.Repository(route.ref.repository, tab = RepositoryTab.Pulls))
        },
        onOpenChecks = { navigator.open(Route.Checks(route.ref)) },
        onOpenRecheck = { navigator.open(Route.Recheck(route.ref)) },
        onOpenReview = { navigator.open(Route.Review(route.ref, it)) },
        onOpenArtifact = { navigator.open(Route.ItemArtifact(it)) },
        onOpenItem = navigator::open,
        onOpenLabel = { label ->
            val pressed = Route.PressedLabel(label, route.ref.number)
            navigator.open(Route.Repository(route.ref.repository, tab = RepositoryTab.Pulls, pressed = pressed))
        },
        onOpenCode = { navigator.open(it.routeFrom(route.ref)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        initialView = route.view,
        requestedView = navigator.requestedView,
        onShowView = navigator::viewShown,
        anchor = anchor,
        layers = { content ->
            DiffPanels(
                panels,
                route.ref,
                viewModelOf = { diffViewModel(it, initialAction = null, container) },
                container.platform::copyText,
                content,
            )
        },
    ) { DiffTabContent(route.ref, it, panels, container, navigator) }
}

/** 1 つの PR の画面では、どのタブも同じ会話を見せる */
@Composable
private fun talkViewModel(
    pull: PullRequestRef,
    container: AppContainer,
) = viewModel { TalkViewModel(pull, container.talkApi, container.peopleApi) }

@Composable
private fun DiffTabContent(
    pull: PullRequestRef,
    tab: DiffTab,
    panels: DiffPanelState,
    container: AppContainer,
    navigator: Navigator,
) = DiffRoute(
    pull = pull,
    commitsViewModel = viewModel { CommitsViewModel(pull, container.pullHistoryApi) },
    talkViewModel = talkViewModel(pull, container),
    viewModelOf = { subject -> diffViewModel(subject, initialAction = null, container) },
    base = tab.base,
    frame = tab.frame,
    panels = panels,
    place = tab.place,
    onShowPlace = tab.onShowPlace,
    writing = tab.writing,
    talkActions = tab.talkActions,
    onOpenReview = { navigator.open(Route.Review(pull, it)) },
    onOpenPage = { navigator.open(it, pull.repository) },
    onOpenInBrowser = container.platform::openInBrowser,
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
)

/** PR の画面から開く、同じ PR の別の画面 */
@Composable
internal fun InPullEntry(
    route: Route.InPull,
    container: AppContainer,
    navigator: Navigator,
) = when (route) {
    is Route.Review -> ReviewEntry(route, container, navigator)
    is Route.Checks -> ChecksEntry(route, container, navigator)
    is Route.Recheck -> RecheckEntry(route, container, navigator)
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
        onOpenCommit = { sha, target -> navigator.open(Route.Pull(route.ref, DiffPlace(target, sha))) },
        onOpenDiff = { navigator.open(Route.Pull(route.ref, DiffPlace(it))) },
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
