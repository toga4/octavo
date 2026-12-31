package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.renderScreen
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.time.Instant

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
            onSelectDatePattern = {},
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
            now = Instant.parse("2026-06-10T12:00:00Z"),
        )
    }

    @Test
    fun dateFormats() = renderDateFormats("settings-dates", DatePattern.Default)

    /** 自由に入力した書式を使っている */
    @Test
    fun customDateFormat() = renderDateFormats("settings-dates-custom", DatePattern("EEE, d MMM[ yyyy]"))

    /** 書式として読めない文を入力している */
    @Test
    fun wrongDateFormat() =
        renderDateFormats("settings-dates-wrong", DatePattern.Default) {
            tap("Custom")
            type("YYYY-MM-DD")
        }

    private fun renderDateFormats(
        name: String,
        pattern: DatePattern,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, interact = interact) {
        DateFormatSheet(pattern, LocalDate(2026, 6, 10), onSelect = {}, onClose = {})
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
