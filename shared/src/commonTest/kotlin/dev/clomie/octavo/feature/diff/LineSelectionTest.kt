package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LineSelectionTest {
    private val file =
        fileOf("@@ -10,5 +10,5 @@\n a\n-b\n-c\n+B\n+C\n d\n@@ -40,2 +40,3 @@\n x\n+y\n z")

    @Test
    fun extendsToTappedLine() {
        val first = file.select(file.line("B"), current = null)
        assertEquals(listOf("B"), file.textsOf(first))

        assertEquals(listOf("B", "C", "d"), file.textsOf(file.select(file.line("d"), first)))
        assertEquals(listOf("a", "b", "c", "B"), file.textsOf(file.select(file.line("a"), first)))
    }

    @Test
    fun startsOverOnDistantLine() {
        val first = file.select(file.line("B"), current = null)

        // 省いた所をまたぐと、続いた行にならない
        assertEquals(listOf("y"), file.textsOf(file.select(file.line("y"), first)))
        val other = fileOf("@@ -1 +1 @@\n-p\n+q", path = "b.kt")
        assertEquals(
            LineSelection("b.kt", other.line("q").key, other.line("q").key),
            other.select(other.line("q"), first),
        )
    }

    @Test
    fun movesEdgesToRow() {
        val selection = file.select(file.line("B"), current = null)

        val longer = checkNotNull(file.move(selection, SelectionEdge.Last, file.line("d").key))
        assertEquals(listOf("B", "C", "d"), file.textsOf(longer))
        assertEquals(
            listOf("d"),
            file.textsOf(checkNotNull(file.move(longer, SelectionEdge.First, file.line("d").key))),
        )
        assertEquals(
            listOf("a", "b", "c", "B", "C", "d"),
            file.textsOf(checkNotNull(file.move(longer, SelectionEdge.First, file.line("a").key))),
        )
        assertEquals(listOf("B"), file.textsOf(checkNotNull(file.move(longer, SelectionEdge.Last, file.line("B").key))))
    }

    @Test
    fun stopsAtOtherEdgeWithOneLine() {
        val both = file.select(file.line("C"), file.select(file.line("B"), null))

        // 反対の端を追い越さず、その行で止める
        assertEquals(listOf("C"), file.textsOf(checkNotNull(file.move(both, SelectionEdge.First, file.line("d").key))))
        assertEquals(listOf("B"), file.textsOf(checkNotNull(file.move(both, SelectionEdge.Last, file.line("a").key))))
    }

    @Test
    fun stopsAtEndsAndGaps() {
        val first = file.select(file.line("a"), current = null)
        assertNull(file.move(first, SelectionEdge.First, file.line("a").key))
        assertNull(file.move(file.select(file.line("d"), null), SelectionEdge.Last, file.line("x").key))
        assertNull(file.move(file.select(file.line("d"), null), SelectionEdge.Last, "gap-1"))
        assertNull(file.move(file.select(file.line("x"), null), SelectionEdge.First, file.line("d").key))
        assertNull(file.move(first, SelectionEdge.Last, "no-such-row"))

        // 省いた所の手前までは広がる
        val toEnd = checkNotNull(file.move(first, SelectionEdge.Last, "gap-1"))
        assertEquals(listOf("a", "b", "c", "B", "C", "d"), file.textsOf(toEnd))
    }

    @Test
    fun findsRowBesideEdge() {
        val selection = file.select(file.line("B"), current = null)

        assertEquals("c", (file.rowBeside(selection, SelectionEdge.First, -1) as DiffRow.Line).code.text)
        assertEquals("C", (file.rowBeside(selection, SelectionEdge.Last, 1) as DiffRow.Line).code.text)
        assertNull(file.rowBeside(file.select(file.line("z"), null), SelectionEdge.Last, 1))
    }

    @Test
    fun pointsToChangedVersion() {
        val mixed = file.select(file.line("d"), file.select(file.line("c"), null))
        assertEquals(NoteAnchor(DiffSide.After, 11, 13, listOf("B", "C", "d")), file.content.anchorOf(mixed))

        val removed = file.select(file.line("c"), file.select(file.line("b"), null))
        assertEquals(NoteAnchor(DiffSide.Before, 11, 12, listOf("b", "c")), file.content.anchorOf(removed))
    }

    @Test
    fun placesNoteBelowItsLastLine() {
        val placement =
            file.content.placeNotes(listOf(note(11, listOf("B", "C")), note(11, listOf("b"), DiffSide.Before)))

        assertEquals(setOf(file.line("C").key, file.line("b").key), placement.byRow.keys)
        assertEquals(emptyList(), placement.detached)
    }

    @Test
    fun followsLinesMovedByPush() {
        val moved = fileOf("@@ -1,6 +1,7 @@\n x\n+new\n p\n x\n q\n B\n x")

        fun keyOf(note: Note) =
            moved.content
                .placeNotes(listOf(note))
                .byRow.keys
                .singleOrNull()

        assertEquals("5-6", keyOf(note(3, listOf("B"))))
        // 同じ文の行がいくつもあれば、元の行番号に近い行を選ぶ
        assertEquals("3-4", keyOf(note(5, listOf("x"))))
        assertEquals("6-7", keyOf(note(20, listOf("x"))))
    }

    @Test
    fun detachesNoteWhenLinesAreGone() {
        val gone = note(11, listOf("B", "changed"))
        // 省いた所をまたいで並ぶ行は、続いた行ではない
        val split = note(13, listOf("d", "x"))

        val placement = file.content.placeNotes(listOf(gone, split))

        assertEquals(listOf(gone), placement.detached)
        // 並びは見つからないが、行番号が省いた所に入るため、その下に出す
        assertEquals(mapOf("gap-1" to listOf(split)), placement.byRow)
    }

    /** PR の途中からの変更では、変更前の行の番号が PR の差分と違うため、変更前の行だけを選べない */
    @Test
    fun selectsOnlyAfterLinesInRange() {
        val range = DiffSubject.Range(PullRequestRef("toga4", "octavo", 42), CommitRange("c", "b", previous = "a"))
        val state = DiffUiState(range, isAtHead = true, files = listOf(file), openKinds = setOf(FileKind.Source))

        assertNull(state.select("a.kt", file.line("b")).selection)
        assertNull(state.copy(isAtHead = false).select("a.kt", file.line("B")).selection)

        val added = state.select("a.kt", file.line("B"))
        assertEquals(listOf("B"), file.textsOf(checkNotNull(added.selection)))
        // 変更後の行と一緒なら、変更後の行番号で示せる
        val wide = added.moveSelection(SelectionEdge.First, file.line("b").key)
        assertEquals(listOf("b", "c", "B"), file.textsOf(checkNotNull(wide.selection)))
        assertEquals(wide.selection, wide.moveSelection(SelectionEdge.Last, file.line("c").key).selection)
    }

    /** PR の先端までの変更には、変更後の行に付いたコメントだけを見せる */
    @Test
    fun placesOnlyAfterNotesInRange() {
        val pull = PullRequestRef("toga4", "octavo", 42)
        val notes = listOf(note(11, listOf("B")), note(11, listOf("b"), DiffSide.Before))
        val whole =
            DiffUiState(DiffSubject.Pull(pull), notes = notes, files = listOf(file), openKinds = setOf(FileKind.Source))
        val range = whole.copy(subject = DiffSubject.Range(pull, CommitRange("c", "b", previous = "a")))

        assertEquals(setOf("b", "B"), whole.notedLines())
        assertEquals(setOf("B"), range.copy(isAtHead = true).notedLines())
        assertEquals(emptySet(), range.notedLines())
    }

    /** コメントを見せる行の文 */
    private fun DiffUiState.notedLines(): Set<String> {
        val section = sections(talks = null).filterIsInstance<DiffSection.File>().single()
        assertEquals(emptyList(), section.notes.detached)
        return section.notes.byRow.keys
            .map { key -> file.content.rows.first { it.key == key } }
            .map { (it as DiffRow.Line).code.text }
            .toSet()
    }

    private fun note(
        start: Int,
        code: List<String>,
        side: DiffSide = DiffSide.After,
    ) = Note(1, PullRequestRef("toga4", "octavo", 42), "a.kt", side, start, start + code.size - 1, code, "直して")

    private fun DiffFileState.line(text: String) =
        content.rows.filterIsInstance<DiffRow.Line>().first { it.code.text == text }

    private fun DiffFileState.textsOf(selection: LineSelection) =
        checkNotNull(content.indicesOf(selection)).map { (content.rows[it] as DiffRow.Line).code.text }

    private fun fileOf(
        patch: String,
        path: String = "a.kt",
    ): DiffFileState {
        val file =
            DiffFile(
                path = path,
                previousPath = null,
                kind = FileKind.Source,
                additions = 0,
                deletions = 0,
                change = DiffFile.Change.Modified,
                hunks = parsePatch(patch),
            )
        return DiffFileState(file, DiffRows(file).build())
    }
}
