package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.feature.login.LoginRoute
import dev.clomie.octavo.feature.login.LoginViewModel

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
