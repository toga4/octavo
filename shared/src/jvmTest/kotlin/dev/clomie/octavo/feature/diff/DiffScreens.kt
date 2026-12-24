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

    @Test
    fun files() = renderScreen("diff-files") { DiffFilesPanel(viewedState(), {}, {}, {}) }

    @Test
    fun viewed() = render("diff-viewed", viewedState())

    private fun viewedState() =
        state.copy(files = state.files.mapIndexed { index, it -> it.copy(isViewed = index == 0, isOpen = index > 0) })

    private fun render(
        name: String,
        state: DiffUiState,
        settings: DisplaySettings = DisplaySettings(),
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { DiffScreen(state, settings, NoDiffActions) }
}

internal object NoDiffActions : DiffActions {
    override fun back() = Unit

    override fun retry() = Unit

    override fun toggleKind(kind: FileKind) = Unit

    override fun toggleFile(path: String) = Unit

    override fun toggleViewed(path: String) = Unit

    override fun show(path: String) = Unit

    override fun onTargetShown() = Unit

    override fun reveal(
        path: String,
        gap: DiffRow.Gap,
    ) = Unit

    override fun setCodeSize(size: Int) = Unit

    override fun openInBrowser(url: String) = Unit
}
