package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() =
        renderScreen("settings") {
            SettingsScreen(
                state =
                    SettingsUiState(
                        DisplaySettings(codeThemes = CodeThemes(dark = CodeTheme.GitHub)),
                        version = "0.1.202",
                        opensLinks = true,
                    ),
                onSelectLineDisplay = {},
                onStepCodeSize = {},
                onSelectCodeTheme = { _, _ -> },
                onBack = {},
                onOpenLinkSettings = {},
                onOpenOrganizationAccess = {},
                onOpenLicenses = {},
                onOpenRelease = {},
                onSignOut = {},
            )
        }

    @Test
    fun codeThemes() = renderThemes("settings-themes", darkTheme = true)

    @Test
    fun lightCodeThemes() = renderThemes("settings-themes-light", darkTheme = false)

    private fun renderThemes(
        name: String,
        darkTheme: Boolean,
    ) = renderScreen(name, darkTheme) {
        CodeThemeSheet(CodeThemes(dark = CodeTheme.GitHub), onSelect = { _, _ -> }, onClose = {})
    }
}
