package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.feature.login.LoginRoute
import dev.clomie.octavo.feature.login.LoginViewModel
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
    OctavoTheme {
        Box(modifier.fillMaxSize().background(OctavoTheme.colors.background)) {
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

@Composable
private fun SignedInApp(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Pulls)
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
                        onOpenPull = { pull -> container.platform.openInBrowser(pull.url) },
                        onOpenSettings = { backStack.add(Route.Settings) },
                    )
                }
                entry<Route.Settings> {
                    SettingsScreen(
                        onBack = { backStack.removeLastOrNull() },
                        onOpenOrganizationAccess = {
                            container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL)
                        },
                        onSignOut = { scope.launch { container.session.signOut() } },
                    )
                }
            },
    )
}
