package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.FullScreenDialog
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Scaled
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.settings.AppTheme
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.LocalTimePattern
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
                override fun openUri(uri: String) = container.openUrl(uri)
            }
        }
    val display by container.displaySettings.state.collectAsStateWithLifecycle()
    // 端末に保存した設定を読み終えるまでは、選んだ配色が分からない
    if (session != Session.State.Restoring) {
        LaunchedEffect(container, display.theme) { container.platform.useTheme(display.theme) }
    }
    OctavoTheme(display.theme.isDark(), display.codeThemes) {
        Scaled(display.size.scale) {
            Box(modifier.fillMaxSize().background(OctavoTheme.colors.background)) {
                when (val current = session) {
                    Session.State.Restoring -> {}

                    is Session.State.SignedOut -> {
                        ScreenScope {
                            LoginRoute(
                                viewModel = viewModel { LoginViewModel(container.deviceFlow, container.session) },
                                cause = current.cause,
                                onCopy = container.platform::copyText,
                                onOpen = container.platform::openInBrowser,
                            )
                        }
                    }

                    is Session.State.SignedIn -> {
                        ScreenScope {
                            CompositionLocalProvider(
                                LocalUriHandler provides uriHandler,
                                LocalDatePattern provides display.datePattern,
                                LocalTimePattern provides display.timePattern,
                            ) { SignedInApp(container) }
                        }
                        if (current.needsScopes) AddScopesDialog(container)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTheme.isDark(): Boolean =
    when (this) {
        AppTheme.System -> isSystemInDarkTheme()
        AppTheme.Light -> false
        AppTheme.Dark -> true
    }

/** 権限を足すためのログイン。見ていた画面に重ね、終わったらそのまま続けられるようにする */
@Composable
private fun AddScopesDialog(container: AppContainer) =
    ScreenScope {
        val viewModel = viewModel { LoginViewModel(container.deviceFlow, container.session) }
        FullScreenDialog(onClose = viewModel::cancel) {
            LoginRoute(
                viewModel,
                cause = null,
                onCopy = container.platform::copyText,
                onOpen = container.platform::openInBrowser,
                isAddingScopes = true,
            )
        }
    }

/** [content] を表示しなくなったら、その中で作った ViewModel を破棄する。ログインし直したときに、前の状態を使わない */
@Composable
private fun ScreenScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalViewModelStoreOwner provides rememberViewModelStoreOwner(), content)
}
