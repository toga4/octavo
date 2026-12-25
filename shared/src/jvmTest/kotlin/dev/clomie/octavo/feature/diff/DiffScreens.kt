package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.notes.FailedCheck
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
            NotesPanel(42, DiffSamples.notes, failures = emptyList(), onPerform = {}, onCopy = {}, onClose = {})
        }

    /** CI の失敗も一緒に渡すかを選べる。押す前と、押して外した後 */
    @Test
    fun notesPanelWithFailures() = renderNotesPanelWithFailures("diff-notes-panel-failures")

    @Test
    fun notesPanelWithoutFailures() =
        renderNotesPanelWithFailures("diff-notes-panel-failures-off") {
            down(FAILURES_X, HAND_BAR_Y)
            advance(32)
            up(FAILURES_X, HAND_BAR_Y)
            advance(480)
        }

    private fun renderNotesPanelWithFailures(
        name: String,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, interact = interact) {
        val failures = listOf("lint", "test").map { FailedCheck(it, "CI", emptyList(), null, null, null) }
        NotesPanel(42, DiffSamples.notes, failures, onPerform = {}, onCopy = {}, onClose = {})
    }

    @Test
    fun viewed() = render("diff-viewed", viewedState())

    @Test
    fun notes() = render("diff-notes", state.copy(notes = DiffSamples.notes))

    /** 1 つのコミットの差分。確認済みの印とコメントを付けない */
    @Test
    fun commit() = render("diff-commit", commitState())

    @Test
    fun commitFiles() =
        renderScreen("diff-commit-files") {
            DiffFilesPanel(
                state = DiffSamples.state(DiffSamples.tree).copy(commit = SHA),
                treeState = rememberFileTreeState(),
                onSelect = {},
                onToggleView = {},
                onClose = {},
            )
        }

    /** 変えたファイルの無い、マージのコミット */
    @Test
    fun emptyCommit() = render("diff-commit-empty", commitState().copy(files = emptyList(), headCommit = SHA))

    private fun commitState() = state.copy(commit = SHA, title = "行の色とタップの処理を切り出す", isMine = null)

    /** ほかの人の PR では、Claude の代わりにレビューを出す */
    @Test
    fun others() = render("diff-others", state.copy(isMine = false))

    @Test
    fun othersWithNotes() = render("diff-others-notes", state.copy(isMine = false, notes = DiffSamples.notes))

    @Test
    fun editor() = render("diff-editor", selected(25, 27))

    /** GitHub に送るコメントには、書式のボタンを付ける */
    @Test
    fun editorOfOthers() = render("diff-editor-others", selected(25, 27).copy(isMine = false))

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

    @Test
    fun textSelected() = renderSelectedText("diff-text-selected", state)

    @Test
    fun textSelectedScroll() =
        renderSelectedText(
            "diff-text-selected-scroll",
            state.copy(display = DisplaySettings(LineDisplay.Scroll, codeSize = 13)),
        )

    /** 横に送ったあとも、選んだ文字の色と持ち手が、文字の位置に合う */
    @Test
    fun textSelectedAfterSideways() =
        renderSelectedText(
            "diff-text-selected-sideways",
            state.copy(display = DisplaySettings(LineDisplay.Scroll, codeSize = 13)),
            before = {
                down(300f, SIDEWAYS_Y)
                advance(32)
                move(260f, SIDEWAYS_Y)
                advance(32)
                move(200f, SIDEWAYS_Y)
                advance(32)
                up(200f, SIDEWAYS_Y)
                advance(960)
            },
        )

    @Test
    fun textSelectedLight() = renderSelectedText("diff-text-selected-light", state, darkTheme = false)

    /** 行を選んでコメントを書いている間に、コードの文字を選ぶ */
    @Test
    fun textSelectedInEditor() = renderSelectedText("diff-text-selected-editor", selected(25, 27), y = ROW_COLOR_Y)

    /** 黄色く選んだ行の上でも、選んだ文字が見える */
    @Test
    fun textSelectedOnMarkedRow() = renderSelectedText("diff-text-selected-marked", selected(25, 27))

    @Test
    fun textSelectedOnMarkedRowLight() =
        renderSelectedText("diff-text-selected-marked-light", selected(25, 27), darkTheme = false)

    /** 「hanging」の語を長押しして、右の「ch」まで引く */
    private fun renderSelectedText(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
        y: Float = HANGING_Y,
        before: Stage.() -> Unit = {},
    ) = renderScreen(
        name,
        darkTheme,
        interact = {
            before()
            down(HANGING_X, y)
            advance(LONG_PRESS_MILLIS)
            move(HANGING_X + 60f, y)
            advance(48)
            up(HANGING_X + 60f, y)
            advance(160)
        },
    ) {
        DiffScreen(
            state,
            onPerform = {},
            onBack = {},
            onOpenReview = {},
            onOpenRecheck = {},
            onOpenInBrowser = {},
            onCopy = {},
        )
    }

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

    private companion object {
        const val SHA = "7be20d1c93f5a81d0e6b47be20d1c93f5a81d0e6"

        /** 長押しと見なす時間 (400 ms) より長い */
        const val LONG_PRESS_MILLIS = 640L

        /** 「val hanging = line.indent + 2」の行の、「hanging」の語の位置 (dp) */
        const val HANGING_X = 100f
        const val HANGING_Y = 280f
        const val SIDEWAYS_Y = 330f

        /** 「private fun rowColor(...」の行の、「rowColor」の語の位置 (dp) */
        const val ROW_COLOR_Y = 508f

        /** CI の失敗も渡すかを選ぶ印の位置 (dp) */
        const val FAILURES_X = 40f
        const val HAND_BAR_Y = 880f
    }

    private fun render(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        DiffScreen(
            state,
            onPerform = {},
            onBack = {},
            onOpenReview = {},
            onOpenRecheck = {},
            onOpenInBrowser = {},
            onCopy = {},
        )
    }
}
