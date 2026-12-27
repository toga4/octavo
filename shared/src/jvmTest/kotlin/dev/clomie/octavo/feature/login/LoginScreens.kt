package dev.clomie.octavo.feature.login

import dev.clomie.octavo.core.github.SignOutCause
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class LoginScreens {
    @Test
    fun waiting() = render("login", WAITING)

    @Test
    fun expired() = render("login-expired", LoginUiState.Failed("Expired"))

    @Test
    fun rejected() = render("login-rejected", WAITING, SignOutCause.Rejected)

    @Test
    fun unreadable() = render("login-unreadable", WAITING, SignOutCause.Unreadable)

    @Test
    fun addingScopes() =
        renderScreen("login-scopes") {
            LoginScreen(WAITING, cause = null, onOpen = {}, onRetry = {}, onRestore = {}, isAddingScopes = true)
        }

    private fun render(
        name: String,
        state: LoginUiState,
        cause: SignOutCause? = null,
    ) = renderScreen(name) { LoginScreen(state, cause, onOpen = {}, onRetry = {}, onRestore = {}) }

    private companion object {
        val WAITING = LoginUiState.Waiting("WDJB-MJHT", "https://github.com/login/device")
    }
}
