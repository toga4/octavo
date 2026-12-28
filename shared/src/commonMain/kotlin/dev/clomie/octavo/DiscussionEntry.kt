package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.feature.discussion.DiscussionRoute
import dev.clomie.octavo.feature.discussion.DiscussionViewModel
import dev.clomie.octavo.feature.discussions.NewDiscussionViewModel
import dev.clomie.octavo.feature.discussions.RepositoryDiscussionsRoute
import dev.clomie.octavo.feature.discussions.RepositoryDiscussionsViewModel
import dev.clomie.octavo.feature.repository.RepositoryTab

@Composable
internal fun DiscussionEntry(
    route: Route.Discussion,
    container: AppContainer,
    navigator: Navigator,
) = DiscussionRoute(
    viewModel =
        viewModel { DiscussionViewModel(route.ref, container.discussionApis, container.displaySettings) },
    onBack = navigator::back,
    onOpenRepository = {
        navigator.openOrReturn(Route.Repository(route.ref.repository, tab = RepositoryTab.Discussions))
    },
    onOpenLabel = { label ->
        val pressed = Route.PressedLabel(label, route.ref.number)
        navigator.open(Route.Repository(route.ref.repository, tab = RepositoryTab.Discussions, pressed = pressed))
    },
    onShare = container.platform::share,
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
    anchor = rememberAnchorState(route.anchor, navigator.requestedAnchor, navigator::anchorShown),
)

/** リポジトリの画面の、Discussions のタブ */
@Composable
internal fun DiscussionsTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) = RepositoryDiscussionsRoute(
    viewModel {
        RepositoryDiscussionsViewModel(route.ref, container.discussionsApi, container.itemFilterApi, route.filter)
    },
    viewModel {
        NewDiscussionViewModel(
            route.ref,
            container.newDiscussionApi,
            container.peopleApi,
            container.discussionDrafts,
        )
    },
    onOpen = navigator::open,
)
