package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkList
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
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

    /** CI の失敗も一緒にコピーするかを選べる。押す前と、押して外した後 */
    @Test
    fun notesPanelWithFailures() = renderNotesPanelWithFailures("diff-notes-panel-failures")

    @Test
    fun notesPanelWithoutFailures() =
        renderNotesPanelWithFailures("diff-notes-panel-failures-off") {
            press(FAILURES_X, HAND_BAR_Y)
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

    /** 行の下の会話・解決した会話・行が差分に無い会話・省いた所の行への会話を、自分のコメントと並べる */
    @Test
    fun talks() = render("diff-talks", state.copy(notes = DiffSamples.notes), talks = TalkSamples.inDiff)

    @Test
    fun talksLight() =
        render("diff-talks-light", state.copy(notes = DiffSamples.notes), darkTheme = false, talks = TalkSamples.inDiff)

    @Test
    fun talksScroll() =
        render(
            "diff-talks-scroll",
            state.copy(display = DisplaySettings(LineDisplay.Scroll, codeSize = 13)),
            talks = TalkSamples.inDiff,
        )

    @Test
    fun talksHidden() =
        render(
            "diff-talks-hidden",
            state.copy(display = DisplaySettings(showsTalks = false)),
            talks = TalkSamples.inDiff,
        )

    /** 会話への返信を書いている間は、会話を入力欄の上に見せ、右下の操作を隠す */
    @Test
    fun replying() =
        render("diff-talks-reply", state, talks = TalkSamples.inDiff, interact = { press(REPLY_X, REPLY_Y) })

    /** 差分を読んだ後に push があった。前に読んだ会話は元の行に残し、新しい会話はファイルの見出しの下に置く */
    @Test
    fun newCommit() =
        renderScreen("diff-new-commit") {
            Screen(
                state.copy(headCommit = "head-1"),
                TalkUiState(state.ref)
                    .show(TalkList("head-1", TalkSamples.inDiff.filterNot { it.id == "gap" }))
                    .show(TalkList("head-2", TalkSamples.inDiff.filterNot { it.id == "outdated" })),
            )
        }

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

    /** ほかの人の PR では、コピーの代わりにレビューを出す */
    @Test
    fun others() = render("diff-others", state.copy(isMine = false))

    @Test
    fun othersWithNotes() = render("diff-others-notes", state.copy(isMine = false, notes = DiffSamples.notes))

    /** 送ったコメントは、GitHub の会話だけを見せる */
    @Test
    fun othersWithTalks() =
        render(
            "diff-others-talks",
            state.copy(isMine = false, notes = DiffSamples.notes),
            talks = TalkSamples.inDiff.filter { it.id == "line" },
        )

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
        Screen(state)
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

        /** 初めの会話の「返信」の位置 (dp) */
        const val REPLY_X = 306f
        const val REPLY_Y = 210f

        /** CI の失敗も含めるかを選ぶ印の位置 (dp) */
        const val FAILURES_X = 40f
        const val HAND_BAR_Y = 880f
    }

    private fun render(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
        talks: List<Talk> = emptyList(),
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) { Screen(state, TalkUiState(state.ref, talks)) }

    @Composable
    private fun Screen(
        state: DiffUiState,
        talks: TalkUiState = TalkUiState(state.ref, emptyList()),
    ) = DiffScreen(
        state,
        talks,
        onPerform = {},
        onPerformTalk = {},
        onReloadTalks = {},
        onBack = {},
        onOpenReview = {},
        onOpenRecheck = {},
        onOpenInBrowser = {},
        onCopy = {},
        markdownActions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
        now = TalkSamples.now,
    )
}
