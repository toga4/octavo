package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.feature.login.LoginRoute
import dev.clomie.octavo.feature.login.LoginViewModel
import dev.clomie.octavo.feature.settings.SettingsRoute
import dev.clomie.octavo.feature.settings.SettingsViewModel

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
                    ScreenScope {
                        LoginRoute(
                            viewModel = viewModel { LoginViewModel(container.deviceFlow, container.session) },
                            onCopy = container.platform::copyText,
                            onOpen = container.platform::openInBrowser,
                        )
                    }
                }

                is Session.State.SignedIn -> {
                    ScreenScope {
                        SettingsRoute(
                            viewModel = viewModel { SettingsViewModel(container.session) },
                            onOpenOrganizationAccess = {
                                container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** [content] を表示しなくなったら、その中で作った ViewModel を破棄する。ログインし直したときに、前の状態を使わない */
@Composable
private fun ScreenScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner(), content)
}
