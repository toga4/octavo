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
                    files =
                        state.files.map {
                            it.copy(isOpen = it.file.kind != FileKind.Source || it.file.hunks == null)
                        },
                ),
        )

    private fun render(
        name: String,
        state: DiffUiState,
        settings: DisplaySettings = DisplaySettings(),
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { DiffScreen(state, settings, NoDiffActions, NoDiffNavigation) }
}

internal object NoDiffActions : DiffActions {
    override fun load() = Unit

    override fun toggleKind(kind: FileKind) = Unit

    override fun toggleFile(path: String) = Unit

    override fun reveal(
        path: String,
        gap: DiffRow.Gap,
    ) = Unit

    override fun setCodeSize(size: Int) = Unit
}

internal object NoDiffNavigation : DiffNavigation {
    override fun back() = Unit

    override fun openInBrowser(url: String) = Unit
}
