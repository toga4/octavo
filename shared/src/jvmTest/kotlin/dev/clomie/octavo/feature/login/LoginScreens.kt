package dev.clomie.octavo.feature.login

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class LoginScreens {
    @Test
    fun waiting() = render("login", LoginUiState.Waiting("WDJB-MJHT", "https://github.com/login/device"))

    @Test
    fun expired() = render("login-expired", LoginUiState.Failed("期限切れ"))

    private fun render(
        name: String,
        state: LoginUiState,
    ) = renderScreen(name) { LoginScreen(state, onOpen = {}, onRetry = {}) }
}
