package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.feature.branches.BranchesRoute
import dev.clomie.octavo.feature.branches.BranchesViewModel

/** リポジトリのブランチの一覧 */
@Composable
internal fun BranchesEntry(
    route: Route.Branches,
    container: AppContainer,
    navigator: Navigator,
) = BranchesRoute(
    viewModel =
        viewModel {
            BranchesViewModel(route.repository, route.view, container.branchesApi, container.refApi)
        },
    route.repository,
    onBack = navigator::back,
    onOpen = { navigator.open(GitHubLink.Folder(CodePlace(route.repository, it))) },
    onOpenPull = { navigator.open(Route.Pull(it)) },
    onNewPull = { navigator.open(Route.NewPull(route.repository, head = it)) },
    onCopy = container.platform::copyText,
    onShare = container.platform::share,
)
