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
    fun scroll() = render("diff-scroll", state.copy(display = DisplaySettings(LineDisplay.Scroll, codeSize = 13)))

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
    fun files() = renderFiles("diff-files")

    @Test
    fun filesLight() = renderFiles("diff-files-light", darkTheme = false)

    private fun renderFiles(
        name: String,
        darkTheme: Boolean = true,
    ) {
        val state = DiffSamples.state(DiffSamples.tree)
        renderScreen(name, darkTheme) {
            DiffFilesPanel(
                state =
                    state.copy(
                        files = state.files.map { it.copy(isViewed = "/core/design/" in it.file.path) },
                        notes = DiffSamples.notes,
                    ),
                treeState = rememberFileTreeState(),
                onSelect = {},
                onToggleView = {},
                onClose = {},
            )
        }
    }

    @Test
    fun notesPanel() =
        renderScreen("diff-notes-panel") {
            NotesPanel(number = 42, notes = DiffSamples.notes, onPerform = {}, onCopy = {}, onClose = {})
        }

    @Test
    fun viewed() = render("diff-viewed", viewedState())

    @Test
    fun notes() = render("diff-notes", state.copy(notes = DiffSamples.notes))

    @Test
    fun editor() = render("diff-editor", selected(25, 27))

    @Test
    fun editorOneLine() = render("diff-editor-one-line", selected(26, 26))

    @Test
    fun editorScroll() =
        render(
            "diff-editor-scroll",
            selected(25, 27).copy(display = DisplaySettings(LineDisplay.Scroll, codeSize = 13)),
        )

    @Test
    fun editorLight() = render("diff-editor-light", selected(25, 27), darkTheme = false)

    private fun selected(
        first: Int,
        last: Int,
    ): DiffUiState {
        val file = state.files.first()

        fun line(number: Int) =
            file.content.rows.first { it is DiffRow.Line && it.line.newNumber == number } as DiffRow.Line
        return state.select(file.file.path, line(first)).select(file.file.path, line(last))
    }

    private fun viewedState() =
        state
            .copy(
                files = state.files.mapIndexed { index, file -> file.copy(isViewed = index == 0, isOpen = index > 0) },
            )

    private fun render(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        DiffScreen(state, onPerform = {}, onBack = {}, onOpenInBrowser = {}, onCopy = {})
    }
}
