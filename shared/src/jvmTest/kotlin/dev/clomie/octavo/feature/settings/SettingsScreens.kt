package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() =
        renderScreen("settings") {
            SettingsScreen(
                opensLinks = true,
                onBack = {},
                onOpenLinkSettings = {},
                onOpenOrganizationAccess = {},
                onSignOut = {},
            )
        }
}
