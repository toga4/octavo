package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() =
        renderScreen("settings") {
            SettingsScreen(
                display = DisplaySettings(),
                onChangeDisplay = {},
                opensLinks = true,
                onBack = {},
                onOpenLinkSettings = {},
                onOpenOrganizationAccess = {},
                onSignOut = {},
            )
        }
}
