package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.feature.diff.DiffNavigation
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.pull.PullNavigation
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.pulls.PullsRoute
import dev.clomie.octavo.feature.pulls.PullsViewModel
import dev.clomie.octavo.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

/** ログインした後の画面 */
@Composable
internal fun SignedInApp(container: AppContainer) {
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Pulls)
    val navigator = remember(backStack) { Navigator(backStack) }
    LaunchedEffect(container, navigator) {
        container.links.collect { link ->
            when (link) {
                is GitHubLink.Pull -> navigator.open(Route.Pull(link.ref))
                is GitHubLink.Diff -> navigator.openDiff(link.ref)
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
                entry<Route.Diff> { route -> DiffEntry(route, container, navigator) }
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

    /** 差分から戻ると、同じ PR の概要が出るようにする */
    fun openDiff(ref: PullRequestRef) {
        if (backStack.lastOrNull() == Route.Diff(ref)) return
        open(Route.Pull(ref))
        open(Route.Diff(ref))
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
        navigation =
            object : PullNavigation {
                override fun back() = navigator.back()

                override fun openDiff() = navigator.openDiff(route.ref)

                override fun openInBrowser(url: String) = container.platform.openInBrowser(url)

                override fun copyText(text: String) = container.platform.copyText(text)
            },
    )
}

@Composable
private fun DiffEntry(
    route: Route.Diff,
    container: AppContainer,
    navigator: Navigator,
) {
    DiffRoute(
        viewModel = viewModel { DiffViewModel(route.ref, container.diffApi, container.displaySettings) },
        navigation =
            object : DiffNavigation {
                override fun back() = navigator.back()

                override fun openInBrowser(url: String) = container.platform.openInBrowser(url)
            },
    )
}

@Composable
private fun SettingsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    val scope = rememberCoroutineScope()
    val display by container.displaySettings.state.collectAsStateWithLifecycle()
    var opensLinks by remember { mutableStateOf(container.platform.opensGitHubLinks()) }
    // OS の設定で切り替えて戻ったときに読み直す
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { opensLinks = container.platform.opensGitHubLinks() }
    SettingsScreen(
        display = display,
        onChangeDisplay = { changed -> scope.launch { container.displaySettings.update { changed } } },
        opensLinks = opensLinks,
        onBack = navigator::back,
        onOpenLinkSettings = container.platform::openLinkSettings,
        onOpenOrganizationAccess = { container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL) },
        onSignOut = { scope.launch { container.session.signOut() } },
    )
}
