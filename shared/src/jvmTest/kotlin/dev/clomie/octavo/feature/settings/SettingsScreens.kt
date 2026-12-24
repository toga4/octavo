package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() =
        renderScreen("settings") {
            SettingsScreen(
                state = SettingsUiState(opensLinks = true),
                onBack = {},
                onOpenLinkSettings = {},
                onOpenOrganizationAccess = {},
                onSignOut = {},
            )
        }
}
