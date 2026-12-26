package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() =
        renderScreen("settings") {
            SettingsScreen(
                state = SettingsUiState(version = "0.1.202", opensLinks = true),
                onSelectLineDisplay = {},
                onStepCodeSize = {},
                onBack = {},
                onOpenLinkSettings = {},
                onOpenOrganizationAccess = {},
                onOpenLicenses = {},
                onOpenRelease = {},
                onSignOut = {},
            )
        }
}
