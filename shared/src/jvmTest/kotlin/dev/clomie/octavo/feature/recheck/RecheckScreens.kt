package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class RecheckScreens {
    private val pull = PullRequestRef("toga4", "octavo", 42)

    @Test
    fun notes() = render("recheck-notes")

    @Test
    fun notesLight() = render("recheck-notes-light", darkTheme = false)

    @Test
    fun noNotes() = render("recheck-empty", state.copy(notes = emptyList()))

    private fun render(
        name: String,
        state: RecheckUiState = this.state,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        RecheckScreen(
            state = state,
            onRefresh = {},
            onPerform = {},
            onBack = {},
            onOpenCommit = { _, _ -> },
            onOpenDiff = {},
            onCopy = {},
        )
    }

    private val traced =
        listOf(
            note(
                1,
                "ui/DiffLine.kt",
                27,
                "Row(Modifier.background(rowColor(line.kind, selected)).clickable { onTap(line.ref) }) {",
                "色の決定とタップの処理は、行ごとの Modifier に切り出して。",
            ) to changed(31, "Row(Modifier.diffRow(line, selected, onTap)) {"),
            note(
                2,
                "settings/SettingsStore.kt",
                35,
                "lineDisplay = LineDisplay.entries.getOrElse(p[LINE_DISPLAY] ?: 0) { LineDisplay.Wrap },",
                "並び順の番号で保存すると、後で項目を足したときにずれる。名前で保存して。",
            ) to
                changed(
                    35,
                    "val saved = p[LINE_DISPLAY]",
                    "val display = LineDisplay.fromName(saved) ?: LineDisplay.Wrap",
                ),
            note(3, "ui/DiffList.kt", 88, "    log(files)", "この行は消して。") to Trace.Changed(null, emptyList()),
            note(
                4,
                "ui/DiffLine.kt",
                32,
                "style = CodeStyle.copy(textIndent = TextIndent(restLine = hanging.ch)),",
                "hanging.ch は文字の幅から毎行計算しているはず。スクロール中に重くならないか測って。",
            ).let { it to Trace.Kept(it.anchor) },
            note(5, "ui/DiffToolbar.kt", 12, "softWrap: Boolean = true,", "この既定値は設定側に寄せて。") to Trace.Lost,
            note(6, "ui/Palette.kt", 8, "val mark = Color(0xFFF5C84B)", "まだ調べていないコメント。") to null,
        )

    private val state =
        RecheckUiState(
            ref = pull,
            headCommit = "7be20d1",
            notes = traced.map { it.first },
            traces = traced.mapNotNull { (note, trace) -> trace?.let { note to it } }.toMap(),
        )

    private fun note(
        id: Int,
        path: String,
        line: Int,
        code: String,
        text: String,
    ) = Note(id, pull, path, DiffSide.After, line, line, listOf(code), text, isHanded = true, commit = "a41c09e8d2")

    private fun changed(
        line: Int,
        vararg code: String,
    ) = Trace.Changed(NoteAnchor(DiffSide.After, line, line + code.size - 1, code.asList()), listOf(line), "7be20d1")
}
