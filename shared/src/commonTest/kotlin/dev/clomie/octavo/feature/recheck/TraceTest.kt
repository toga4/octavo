package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import kotlin.test.Test
import kotlin.test.assertEquals

class TraceTest {
    private val file = listOf("fun a() {", "    val b = 1", "    val c = 2", "    val d = 3", "}")

    @Test
    fun followsMovedLines() {
        val now = listOf("import x", "") + file

        assertEquals(kept(4, "    val b = 1", "    val c = 2"), note(2..3).traceIn(FileVersions(file, now)))
    }

    /** 書いた行のすぐ隣に足した行では、変わったとみなさない */
    @Test
    fun ignoresNeighbors() {
        val now = file.take(2) + "    val x = 9" + file.drop(2)

        assertEquals(kept(2, "    val b = 1"), note(2..2).traceIn(FileVersions(file, now)))
    }

    @Test
    fun findsChangedLine() {
        val now = file.toMutableList().also { it[2] = "    val c = load()" }

        assertEquals(
            changed(3, listOf("    val c = load()"), added = listOf(3)),
            note(3..3).traceIn(FileVersions(file, now)),
        )
    }

    /** 残った行も含めて見せるが、足した行だけを、変えたコミットを探すのに使う */
    @Test
    fun findsLineAddedInside() {
        val now = file.take(2) + "    val x = 9" + file.drop(2)

        assertEquals(
            changed(2, listOf("    val b = 1", "    val x = 9", "    val c = 2"), added = listOf(3)),
            note(2..3).traceIn(FileVersions(file, now)),
        )
    }

    /** 書いた行より広く書き換えると、どの行に当たるかを決められないため、書き換えた所をすべて見せる */
    @Test
    fun showsWholeRewrite() {
        val now = listOf("fun a() {", "    val all = load()", "    use(all)", "}")

        assertEquals(
            changed(2, listOf("    val all = load()", "    use(all)"), added = listOf(2, 3)),
            note(3..3).traceIn(FileVersions(file, now)),
        )
    }

    @Test
    fun findsRemovedLines() {
        val now = listOf("fun a() {", "}")

        assertEquals(Trace.Changed(place = null, added = emptyList()), note(2..4).traceIn(FileVersions(file, now)))
        assertEquals(
            Trace.Changed(place = null, added = emptyList()),
            note(5..5).traceIn(FileVersions(file, file.take(4))),
        )
    }

    /** 書いた時点のファイルを読めなければ、同じ行を探す */
    @Test
    fun findsSameLineWithoutOriginal() {
        assertEquals(kept(3, "    val c = 2"), note(3..3).traceIn(FileVersions(null, file)))
        assertEquals(Trace.Lost, note(3..3).traceIn(FileVersions(null, file.take(2))))
        assertEquals(kept(3, "    val c = 2"), note(3..3).traceIn(FileVersions(listOf("書いた行と違うファイル"), file)))
    }

    /** 違う所が広すぎて比べきれないときも、同じ行を探す */
    @Test
    fun findsSameLineInHugeRewrite() {
        val then = listOf("target") + List(3000) { "old $it" }
        val now = List(3000) { "new $it" } + "target"
        val note = Note(1, Pull, "a.kt", DiffSide.After, 1, 1, listOf("target"), "直して")

        assertEquals(kept(3001, "target"), note.traceIn(FileVersions(then, now)))
    }

    @Test
    fun losesRemovedFile() = assertEquals(Trace.Lost, note(3..3).traceIn(FileVersions(file, null)))

    /** 消した行への「消さないで」は、行が戻ったときに直ったとみなす */
    @Test
    fun findsRestoredLine() {
        val removed = Note(1, Pull, "a.kt", DiffSide.Before, 3, 3, listOf("    val c = 2"), "消さないで")
        val without = file - "    val c = 2"

        assertEquals(
            changed(3, listOf("    val c = 2"), added = listOf(3)),
            removed.traceIn(FileVersions(without, file)),
        )
        assertEquals(Trace.Kept(removed.anchor), removed.traceIn(FileVersions(without, without)))
        assertEquals(Trace.Kept(removed.anchor), removed.traceIn(FileVersions(null, null)))
        // 書いた時点にも同じ行がほかにあれば、戻したのかを決められない
        assertEquals(Trace.Lost, removed.traceIn(FileVersions(file, file)))
    }

    private fun note(lines: IntRange) =
        Note(
            1,
            Pull,
            "a.kt",
            DiffSide.After,
            lines.first,
            lines.last,
            file.slice(lines.first - 1..lines.last - 1),
            "直して",
        )

    private fun kept(
        start: Int,
        vararg code: String,
    ) = Trace.Kept(NoteAnchor(DiffSide.After, start, start + code.size - 1, code.asList()))

    private fun changed(
        start: Int,
        code: List<String>,
        added: List<Int>,
    ) = Trace.Changed(NoteAnchor(DiffSide.After, start, start + code.size - 1, code), added)

    private companion object {
        val Pull = PullRequestRef("toga4", "octavo", 42)
    }
}
