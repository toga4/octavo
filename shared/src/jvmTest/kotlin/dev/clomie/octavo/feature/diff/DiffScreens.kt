package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.notes.Note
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
    fun files() =
        renderScreen("diff-files") {
            DiffFilesPanel(viewedState().copy(notes = DiffSamples.notes), {}, {}, {})
        }

    @Test
    fun notesPanel() =
        renderScreen("diff-notes-panel") {
            NotesPanel(number = 42, notes = DiffSamples.notes, onCopy = {}, onRemove = {}, onClose = {})
        }

    @Test
    fun viewed() = render("diff-viewed", viewedState())

    @Test
    fun notes() = render("diff-notes", state.copy(notes = DiffSamples.notes))

    @Test
    fun editor() {
        val file = state.files.first()

        fun line(number: Int) =
            file.content.rows.first { it is DiffRow.Line && it.line.newNumber == number } as DiffRow.Line
        val selection = file.select(line(27), file.select(line(25), null))
        render("diff-editor", state.copy(selection = selection))
    }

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

    override fun selectLine(
        path: String,
        row: DiffRow.Line,
    ) = Unit

    override fun moveSelection(
        edge: SelectionEdge,
        step: Int,
    ) = Unit

    override fun clearSelection() = Unit

    override fun addNote(text: String) = Unit

    override fun copyNotes(notes: List<Note>) = Unit

    override fun removeNote(id: Int) = Unit

    override fun setCodeSize(size: Int) = Unit

    override fun openInBrowser(url: String) = Unit
}
