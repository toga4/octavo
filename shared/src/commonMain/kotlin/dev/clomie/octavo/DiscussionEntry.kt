package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.feature.discussion.DiscussionRoute
import dev.clomie.octavo.feature.discussion.DiscussionViewModel

@Composable
internal fun DiscussionEntry(
    route: Route.Discussion,
    container: AppContainer,
    navigator: Navigator,
) = DiscussionRoute(
    viewModel =
        viewModel {
            DiscussionViewModel(route.ref, container.discussionApi, container.peopleApi, container.displaySettings)
        },
    onBack = navigator::back,
    onOpenRepository = { navigator.openOrReturn(Route.Repository(route.ref.repository)) },
    onShare = container.platform::share,
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
)
