package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class DiffScreens {
    private val state = DiffSamples.state(DiffSamples.files)

    @Test
    fun wrap() = render("diff-wrap", state)

    @Test
    fun light() = render("diff-light", state, darkTheme = false)

    @Test
    fun scroll() = render("diff-scroll", state, DisplaySettings(LineDisplay.Scroll, codeSize = 13))

    @Test
    fun folded() =
        render(
            "diff-folded",
            state
                .copy(
                    omittedFiles = 120,
                    files =
                        state.files.map {
                            it.copy(isOpen = it.file.kind != FileKind.Source || it.file.hunks == null)
                        },
                ),
        )

    @Test
    fun files() = renderScreen("diff-files") { DiffFilesPanel(viewedState(), {}, {}, {}) }

    @Test
    fun viewed() = render("diff-viewed", viewedState())

    private fun viewedState() =
        state
            .copy(
                files = state.files.mapIndexed { index, file -> file.copy(isViewed = index == 0, isOpen = index > 0) },
            )

    private fun render(
        name: String,
        state: DiffUiState,
        settings: DisplaySettings = DisplaySettings(),
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { DiffScreen(state, settings, onPerform = {}, onBack = {}, onOpenInBrowser = {}) }
}
