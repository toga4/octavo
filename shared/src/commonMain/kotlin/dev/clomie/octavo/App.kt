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
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.feature.diff.DiffRoute
import dev.clomie.octavo.feature.diff.DiffViewModel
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
    LaunchedEffect(container) { container.restore() }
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
                    backStack.open(Route.Pull(link.ref))
                }

                is GitHubLink.Diff -> {
                    // 差分から戻ると、同じ PR の概要が出るようにする
                    if (backStack.lastOrNull() != Route.Diff(link.ref)) {
                        backStack.open(Route.Pull(link.ref))
                        backStack.add(Route.Diff(link.ref))
                    }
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
                    val notes by container.notes.state.collectAsStateWithLifecycle()
                    PullsRoute(
                        viewModel = viewModel { PullsViewModel(container.pullsApi) },
                        notes = notes,
                        onOpenPull = { backStack.add(Route.Pull(it)) },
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

                                override fun openDiff() {
                                    backStack.add(Route.Diff(route.ref))
                                }

                                override fun openInBrowser(url: String) = container.platform.openInBrowser(url)

                                override fun copyText(text: String) = container.platform.copyText(text)
                            },
                    )
                }
                entry<Route.Diff> { route ->
                    DiffRoute(
                        viewModel =
                            viewModel {
                                DiffViewModel(
                                    route.ref,
                                    container.diffApi,
                                    container.displaySettings,
                                    container.notes,
                                )
                            },
                        onBack = { backStack.removeLastOrNull() },
                        onOpenInBrowser = container.platform::openInBrowser,
                        onCopy = container.platform::copyText,
                    )
                }
                entry<Route.Settings> {
                    val display by container.displaySettings.state.collectAsStateWithLifecycle()
                    var opensLinks by remember { mutableStateOf(container.platform.opensGitHubLinks()) }
                    // OS の設定で切り替えて戻ったときに読み直す
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        opensLinks = container.platform.opensGitHubLinks()
                    }
                    SettingsScreen(
                        display = display,
                        onChangeDisplay = { scope.launch { container.displaySettings.update { _ -> it } } },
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

/** 同じ画面を続けて重ねない */
private fun MutableList<NavKey>.open(route: Route) {
    if (lastOrNull() != route) add(route)
}
