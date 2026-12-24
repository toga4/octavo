package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.feature.login.LoginRoute
import dev.clomie.octavo.feature.login.LoginViewModel
import dev.clomie.octavo.feature.pull.PullNavigation
import dev.clomie.octavo.feature.pull.PullRoute
import dev.clomie.octavo.feature.pull.PullViewModel
import dev.clomie.octavo.feature.pulls.PullsRoute
import dev.clomie.octavo.feature.pulls.PullsViewModel
import dev.clomie.octavo.feature.settings.SettingsScreen
import kotlinx.coroutines.launch

@Composable
fun App(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val session by container.session.state.collectAsStateWithLifecycle()
    LaunchedEffect(container) { container.session.restore() }
    val uriHandler =
        remember(container) {
            object : UriHandler {
                override fun openUri(uri: String) = container.openLink(uri)
            }
        }
    OctavoTheme {
        Box(modifier.fillMaxSize().background(OctavoTheme.colors.background)) {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                when (session) {
                    Session.State.Restoring -> {}

                    Session.State.SignedOut -> {
                        LoginRoute(
                            viewModel = viewModel { LoginViewModel(container.deviceFlow, container.session) },
                            onCopy = container.platform::copyText,
                            onOpen = container.platform::openInBrowser,
                        )
                    }

                    is Session.State.SignedIn -> {
                        SignedInApp(container)
                    }
                }
            }
        }
    }
}

@Composable
private fun SignedInApp(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Pulls)
    LaunchedEffect(container, backStack) {
        container.links.collect { link ->
            when (link) {
                is GitHubLink.Pull -> {
                    val route = Route.Pull(link.ref)
                    if (backStack.lastOrNull() != route) backStack.add(route)
                }

                is GitHubLink.Unsupported -> {
                    container.platform.openInBrowser(link.url)
                }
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
                entry<Route.Pulls> {
                    PullsRoute(
                        viewModel = viewModel { PullsViewModel(container.pullsApi) },
                        onOpenPull = { pull -> backStack.add(Route.Pull(pull)) },
                        onOpenSettings = { backStack.add(Route.Settings) },
                    )
                }
                entry<Route.Pull> { route ->
                    PullRoute(
                        viewModel = viewModel { PullViewModel(route.ref, container.pullApi) },
                        navigation =
                            object : PullNavigation {
                                override fun back() {
                                    backStack.removeLastOrNull()
                                }

                                override fun openDiff() = openInBrowser("${route.ref.url}/files")

                                override fun openInBrowser(url: String) = container.platform.openInBrowser(url)

                                override fun copyText(text: String) = container.platform.copyText(text)
                            },
                    )
                }
                entry<Route.Settings> {
                    var opensLinks by remember { mutableStateOf(container.platform.opensGitHubLinks()) }
                    // OS の設定で切り替えて戻ったときに読み直す
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        opensLinks = container.platform.opensGitHubLinks()
                    }
                    SettingsScreen(
                        opensLinks = opensLinks,
                        onBack = { backStack.removeLastOrNull() },
                        onOpenLinkSettings = container.platform::openLinkSettings,
                        onOpenOrganizationAccess = {
                            container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL)
                        },
                        onSignOut = { scope.launch { container.session.signOut() } },
                    )
                }
            },
    )
}
