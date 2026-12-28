package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class SettingsScreens {
    @Test
    fun settings() = render("settings")

    /** 通知を右へ滑らせたときの操作を選んでいる */
    @Test
    fun choosingSwipe() = render("settings-swipes") { tap("Swipe notifications right") }

    private fun render(
        name: String,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, interact = interact) {
        SettingsScreen(
            state =
                SettingsUiState(
                    DisplaySettings(codeThemes = CodeThemes(dark = CodeTheme.GitHub)),
                    version = "0.1.202",
                    opensLinks = true,
                ),
            onSelectTheme = {},
            onSelectSize = {},
            onSelectLineDisplay = {},
            onStepCodeSize = {},
            onSelectCodeTheme = { _, _ -> },
            onSelectSwipeRight = {},
            onSelectSwipeLeft = {},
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
