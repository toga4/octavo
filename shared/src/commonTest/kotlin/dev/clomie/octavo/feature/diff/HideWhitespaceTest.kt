package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 読んだ差分のまま、空白だけの変更を隠し、戻す */
class HideWhitespaceTest {
    private val changed = file("a.kt", "@@ -1,4 +1,4 @@\n-a\n-b\n+  a\n+c\n d\n e")
    private val indented = file("b.kt", "@@ -1 +1 @@\n-a\n+  a")
    private val loaded = LoadedDiff(diff(changed, indented), hidesWhitespace = false)

    @Test
    fun hidesAndShowsAgain() {
        assertTrue(loaded.hasSpaceChanges)
        assertEquals(listOf("a", "b", "  a", "c", "d", "e"), loaded.textsOf("a.kt"))

        val hidden = loaded.with(hidesWhitespace = true)
        assertEquals(listOf("  a", "b", "c", "d", "e"), hidden.textsOf("a.kt"))
        val (file, spaces) = hidden.initialFiles.map { it.file }
        assertEquals(1 to 1, file.additions to file.deletions)
        assertTrue(spaces.isSpaceOnly && spaces.hasNoLines)

        assertEquals(loaded.textsOf("b.kt"), hidden.with(hidesWhitespace = false).textsOf("b.kt"))
    }

    /** 元の差分がファイルの終わりを含めば、行をまとめた後も、下に省いた行があるように見せない */
    @Test
    fun keepsEndOfFile() {
        val rows = loaded.with(hidesWhitespace = true).file("a.kt").rows()

        assertFalse(rows.rows.any { it is DiffRow.Gap })
    }

    /** 確認済みの印と、折りたたみは残す。行の名前が変わるため、選んだ行は外す */
    @Test
    fun keepsMarks() {
        loaded.viewedPaths = setOf("b.kt")
        val state =
            DiffUiState(
                DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)),
                files = loaded.initialFiles.map { it.view(isViewed = it.file.path == "b.kt") },
                selection = LineSelection("a.kt", "1-null", "1-null"),
            )

        val next = loaded.with(hidesWhitespace = true)
        val shown = state.replaceRows(next.initialFiles)

        assertEquals(setOf("b.kt"), next.viewedPaths)
        assertEquals(listOf(false, true), shown.files.map { it.isViewed })
        assertEquals(listOf(true, false), shown.files.map { it.isOpen })
        assertEquals(null, shown.selection)
    }

    /** 消した行に付けたコメントは、まとめた行に残す。行が無くなったファイルでは、見出しの下に置く */
    @Test
    fun keepsNotes() {
        val removed = note("a.kt", listOf("a"))
        val space = note("b.kt", listOf("a"))
        val hidden = loaded.with(hidesWhitespace = true)

        assertEquals(
            mapOf("1-1" to listOf(removed)),
            hidden
                .file("a.kt")
                .rows()
                .placeNotes(listOf(removed))
                .byRow,
        )
        assertEquals(
            listOf(space),
            hidden
                .file("b.kt")
                .rows()
                .placeNotes(listOf(space))
                .detached,
        )

        val state =
            DiffUiState(
                DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)),
                files = hidden.initialFiles,
                openKinds = setOf(FileKind.Source),
                notes = listOf(space),
            )
        assertEquals(true, state.sections(emptyList()).findFile("b.kt")?.hasDetached)
    }

    @Test
    fun ignoresOtherChanges() =
        assertFalse(LoadedDiff(diff(file("a.kt", "@@ -1 +1 @@\n-a\n+b")), hidesWhitespace = true).hasSpaceChanges)

    private fun LoadedDiff.textsOf(path: String) =
        file(path)
            .rows()
            .rows
            .filterIsInstance<DiffRow.Line>()
            .map { it.line.text }

    /** 変更前の 1 行目に付けたコメント */
    private fun note(
        path: String,
        code: List<String>,
    ) = Note(1, PullRequestRef("toga4", "octavo", 42), path, DiffSide.Before, 1, 1, code, "ここを直して")

    private fun diff(vararg files: DiffFile) =
        Diff("id", "Title", headCommit = "head", isMine = null, files = files.toList(), viewedPaths = emptySet())

    private fun file(
        path: String,
        patch: String,
    ) = DiffFile(path, null, FileKind.Source, 0, 0, DiffFile.Change.Modified, parsePatch(patch))
}
