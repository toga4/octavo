package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.Pattern
import dev.clomie.octavo.core.time.TimePattern
import dev.clomie.octavo.renderScreen
import kotlinx.datetime.LocalDate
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
            onSelectDatePattern = {},
            onSelectTimePattern = {},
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
            today = LocalDate(2026, 6, 10),
        )
    }

    @Test
    fun dateFormats() = renderPatterns("settings-dates", dates, DatePattern.Default)

    /** 自由に入力した書式を使っている */
    @Test
    fun customDateFormat() = renderPatterns("settings-dates-custom", dates, DatePattern("EEE, d MMM[ yyyy]"))

    /** 書式として読めない文を入力している */
    @Test
    fun wrongDateFormat() =
        renderPatterns("settings-dates-wrong", dates, DatePattern.Default) {
            tap("Custom")
            type("YYYY-MM-DD")
        }

    @Test
    fun timeFormats() = renderPatterns("settings-times", TimeFormat, TimePattern.Default)

    @Test
    fun customTimeFormat() = renderPatterns("settings-times-custom", TimeFormat, TimePattern("hh:mm:ss a"))

    private val dates = DateFormat(LocalDate(2026, 6, 10))

    private fun <P : Pattern> renderPatterns(
        name: String,
        kind: PatternKind<P>,
        pattern: P,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, interact = interact) {
        PatternSheet(kind, pattern, onSelect = {}, onClose = {})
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
