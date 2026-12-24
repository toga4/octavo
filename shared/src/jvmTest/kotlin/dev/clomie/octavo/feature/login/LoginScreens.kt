package dev.clomie.octavo.feature.login

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class LoginScreens {
    @Test
    fun waiting() = render("login", LoginState.Waiting("WDJB-MJHT", "https://github.com/login/device"))

    @Test
    fun expired() = render("login-expired", LoginState.Failed("期限切れ"))

    private fun render(
        name: String,
        state: LoginState,
    ) = renderScreen(name) { LoginScreen(state, onOpen = {}, onRetry = {}) }
}
