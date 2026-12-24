package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.pulls.PullsRoute
import dev.clomie.octavo.feature.pulls.PullsViewModel
import dev.clomie.octavo.feature.settings.SettingsRoute
import dev.clomie.octavo.feature.settings.SettingsViewModel

/** ログインした後の画面 */
@Composable
internal fun SignedInApp(container: AppContainer) {
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Pulls)
    val navigator = remember(backStack) { Navigator(backStack) }
    LaunchedEffect(container, navigator) {
        container.links.collect { link ->
            when (link) {
                is GitHubLink.Pull -> navigator.open(Route.Pull(link.ref))
                is GitHubLink.Unsupported -> container.platform.openInBrowser(link.url)
            }
        }
    }
    NavDisplay(
        backStack = backStack,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<Route.Pulls> { PullsEntry(container, navigator) }
                entry<Route.Pull> { route -> PullEntry(route, container, navigator) }
                entry<Route.Settings> { SettingsEntry(container, navigator) }
            },
    )
}

/** 画面を重ねる・戻る操作 */
private class Navigator(
    private val backStack: MutableList<NavKey>,
) {
    fun back() {
        backStack.removeLastOrNull()
    }

    /** 同じ画面を続けて重ねない */
    fun open(route: Route) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }
}

@Composable
private fun PullsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    PullsRoute(
        viewModel = viewModel { PullsViewModel(container.pullsApi) },
        onOpenPull = { navigator.open(Route.Pull(it)) },
        onOpenSettings = { navigator.open(Route.Settings) },
    )
}

@Composable
private fun PullEntry(
    route: Route.Pull,
    container: AppContainer,
    navigator: Navigator,
) {
    PullRoute(
        viewModel = viewModel { PullViewModel(route.ref, container.pullApi) },
        onBack = navigator::back,
        onOpenDiff = { container.platform.openInBrowser("${route.ref.url}/files") },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
    )
}

@Composable
private fun SettingsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    SettingsRoute(
        viewModel = viewModel { SettingsViewModel(container.session, container.platform::opensGitHubLinks) },
        onBack = navigator::back,
        onOpenLinkSettings = container.platform::openLinkSettings,
        onOpenOrganizationAccess = { container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL) },
    )
}
