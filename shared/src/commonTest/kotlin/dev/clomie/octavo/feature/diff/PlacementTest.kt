package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkPlace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class PlacementTest {
    /** 100 行のファイルで、11 行目を消し、51 行目の後ろに 1 行足した差分。省いた所は 0 から 2 の番号を持つ */
    private val file =
        DiffFile(
            path = "a.kt",
            previousPath = null,
            kind = FileKind.Source,
            additions = 0,
            deletions = 0,
            change = DiffFile.Change.Modified,
            hunks =
                parsePatch(
                    "@@ -8,7 +8,6 @@\n l8\n l9\n l10\n-l11\n l12\n l13\n l14\n" +
                        "@@ -49,6 +48,7 @@\n l49\n l50\n l51\n+new\n l52\n l53\n l54",
                ),
        )
    private val content =
        DiffContent(
            "a.kt",
            (1..100)
                .map { "l$it" }
                .filter { it != "l11" }
                .toMutableList()
                .apply { add(50, "new") },
        )

    @Test
    fun placesNoteWrittenInHiddenLinesBelowGap() {
        val before = note(4, listOf("l4", "l5"))
        val between = note(20, listOf("l20", "l21"))
        val removedSide = note(30, listOf("l30"), DiffSide.Before)
        val last = note(90, listOf("l90"))

        val placement = DiffRows(file).build().placeNotes(listOf(before, between, removedSide, last))

        assertEquals(
            mapOf("gap-0" to listOf(before), "gap-1" to listOf(between, removedSide), "gap-2" to listOf(last)),
            placement.byRow,
        )
        assertEquals(emptyList(), placement.detached)
    }

    @Test
    fun placesNoteOnLineWhenLinesAreOpen() {
        val note = note(20, listOf("l20", "l21"))

        val rows = DiffRows(file).build(content, mapOf(1 to Revealed(top = 20, bottom = 0)))
        val placement = rows.placeNotes(listOf(note))

        assertEquals(mapOf("21-20" to listOf(note)), placement.byRow)
    }

    @Test
    fun detachesNoteOutsideGaps() {
        // 差分の中で、書いた時点のコードと違う行になった
        val changed = note(9, listOf("l9", "other"))

        val placement = DiffRows(file).build().placeNotes(listOf(changed))

        assertEquals(emptyMap(), placement.byRow)
        assertEquals(listOf(changed), placement.detached)
    }

    @Test
    fun placesNoteBelowGapWhenLinesReachIntoGap() {
        // 差分の最後の行から、省いた所へ続く行
        val straddling = note(13, listOf("l14", "l15"))
        // 省いた行を一部だけ開いた後で、開いた行から省いた所へ続く行
        val partlyOpen = note(15, listOf("l16", "l17", "l18"))

        val placement = DiffRows(file).build().placeNotes(listOf(straddling))
        val opened =
            DiffRows(file).build(content, mapOf(1 to Revealed(top = 2, bottom = 0))).placeNotes(listOf(partlyOpen))

        assertEquals(mapOf("gap-1" to listOf(straddling)), placement.byRow)
        assertEquals(mapOf("gap-1" to listOf(partlyOpen)), opened.byRow)
        assertEquals(emptyList(), placement.detached + opened.detached)
    }

    @Test
    fun placesNoteInGapOnlyWhenGapCoversItsLines() {
        // 省いた所に入る行番号は、前後の行の番号から決まり、先頭と末尾の省いた所も同じ
        val inFirst = note(7, listOf("l7"))
        val inHunk = note(8, listOf("x8"))

        val placement = DiffRows(file).build().placeNotes(listOf(inFirst, inHunk))

        assertEquals(mapOf("gap-0" to listOf(inFirst)), placement.byRow)
        assertEquals(listOf(inHunk), placement.detached)
    }

    @Test
    fun matchesPlainCodeOnlyAtSameNumberOrWhenUnique() {
        val repeated = DiffRows(fileOf("@@ -1,5 +1,6 @@\n }\n a\n }\n b\n }\n+c")).build()

        fun keyOf(note: Note) =
            repeated
                .placeNotes(listOf(note))
                .byRow.keys
                .singleOrNull()

        assertEquals("3-3", keyOf(note(3, listOf("}"))))
        // 近い行が 2 つあっても、遠くの別の行に付けない
        assertEquals(null, keyOf(note(20, listOf("}"))))
        assertEquals(null, keyOf(note(2, listOf("}"))))
        // 候補が 1 つだけなら、遠くても付ける
        assertEquals("2-2", keyOf(note(20, listOf("a"))))
        assertEquals("4-4", keyOf(note(20, listOf("b"))))
        val single = DiffRows(fileOf("@@ -1,3 +1,3 @@\n a\n \n b")).build()
        assertEquals(
            "2-2",
            single
                .placeNotes(listOf(note(9, listOf(""))))
                .byRow.keys
                .single(),
        )
    }

    @Test
    fun choosesNearestLineForCodeWithWords() {
        val repeated = DiffRows(fileOf("@@ -1,5 +1,5 @@\n x\n a\n x\n b\n x")).build()

        assertEquals(
            "3-3",
            repeated
                .placeNotes(listOf(note(4, listOf("x"))))
                .byRow.keys
                .single(),
        )
        assertEquals(
            "5-5",
            repeated
                .placeNotes(listOf(note(40, listOf("x"))))
                .byRow.keys
                .single(),
        )
    }

    @Test
    fun detachesNoteWithoutCode() {
        val empty = note(9, emptyList())

        val placement = DiffRows(file).build().placeNotes(listOf(empty))

        assertEquals(listOf(empty), placement.detached)
    }

    /** 会話は、GitHub が返す今の差分での行番号の行に置く。行が無くなった会話と、ファイル全体への会話は、見出しの下に置く */
    @Test
    fun placesTalksByLineNumber() {
        val added = talk("added", 51)
        val removed = talk("removed", 11, DiffSide.Before)
        val hidden = talk("hidden", 20)
        val outdated = talk("outdated", line = null)

        val placement = DiffRows(file).build().placeTalks(listOf(added, removed, hidden, outdated))

        assertEquals(
            mapOf("null-51" to listOf(added), "11-null" to listOf(removed), "gap-1" to listOf(hidden)),
            placement.byRow,
        )
        assertEquals(listOf(outdated), placement.detached)
    }

    /** 隠していても未解決の数は数え、一覧での位置は、見せているときだけ返す */
    @Test
    fun findsShownTalk() {
        val state =
            DiffUiState(
                DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)),
                files = listOf(DiffFileState(file, DiffRows(file).build())),
                openKinds = setOf(FileKind.Source),
            )
        val talks = listOf(talk("outdated", line = null), talk("line", 8), talk("done", 9).copy(isResolved = true))
        val shown = state.sections(talks)
        val hidden = state.copy(display = DisplaySettings(showsTalks = false)).sections(talks)
        val folded = state.update("a.kt", DiffFileState::toggleOpen).sections(talks)

        // 見出し、行の無い会話、省いた所の次に、8 行目がある
        assertEquals(listOf(1, 3), listOf("outdated", "line").map { id -> shown.indexOfTalk { it.id == id } })
        assertEquals(listOf(null, null), listOf(hidden, folded).map { it.indexOfTalk { talk -> talk.id == "line" } })
        assertEquals(listOf(2, 2, 2), listOf(shown, hidden, folded).map { it.findFile("a.kt")?.unresolvedCount })
    }

    /** ほかの人の PR に送ったコメントは、GitHub の会話と 2 重に見せない。会話を読めないうちは、送ったコメントを見せる */
    @Test
    fun omitsSentNotesShownAsTalks() {
        val sent = note(20, listOf("l20")).copy(id = 1, isHanded = true)
        val draft = note(21, listOf("l21")).copy(id = 2)
        val others =
            DiffUiState(
                DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)),
                isMine = false,
                files = listOf(DiffFileState(file, DiffRows(file).build())),
                openKinds = setOf(FileKind.Source),
                notes = listOf(sent, draft),
            )

        fun DiffUiState.shownNotes(talks: List<Talk>?) =
            sections(talks)
                .findFile("a.kt")
                ?.notes
                ?.byRow
                ?.values
                ?.flatten()

        assertEquals(listOf(draft), others.shownNotes(listOf(talk("sent", 20))))
        assertEquals(listOf(sent, draft), others.shownNotes(talks = null))
        // 自分の PR のコメントは コピーするだけで、GitHub には無い
        assertEquals(listOf(sent, draft), others.copy(isMine = true).shownNotes(listOf(talk("other", 20))))
    }

    @Test
    fun reusesPlacementWhileNotesAndRowsStay() {
        val rows = DiffRows(file).build()
        val notes = listOf(note(20, listOf("l20")))

        val placed = rows.placeNotes(notes)

        assertSame(placed, rows.placeNotes(notes.toList()))
        assertNotSame(placed, rows.placeNotes(listOf(note(21, listOf("l21")))))
    }

    @Test
    fun doesNotPlaceAgainWhenOtherStateChanges() {
        val note = note(20, listOf("l20"))
        val state =
            DiffUiState(
                DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)),
                files = listOf(DiffFileState(file, DiffRows(file).build())),
                openKinds = setOf(FileKind.Source),
                notes = listOf(note),
            )
        val loading = state.copy(files = state.files.map { it.copy(loadingGap = 1, isViewed = true) })

        fun placement(state: DiffUiState) = (state.sections(emptyList()).single() as DiffSection.File).notes

        assertSame(placement(state), placement(loading))
    }

    private fun talk(
        id: String,
        line: Int?,
        side: DiffSide = DiffSide.After,
    ) = Talk(id, posts = emptyList(), place = TalkPlace(DiffPosition("a.kt", side, line), lines = null, emptyList()))

    private fun note(
        start: Int,
        code: List<String>,
        side: DiffSide = DiffSide.After,
    ) = Note(
        1,
        PullRequestRef("toga4", "octavo", 42),
        "a.kt",
        side,
        start,
        start + maxOf(code.size, 1) - 1,
        code,
        "直して",
    )

    private fun fileOf(patch: String) =
        DiffFile(
            path = "a.kt",
            previousPath = null,
            kind = FileKind.Source,
            additions = 0,
            deletions = 0,
            change = DiffFile.Change.Modified,
            hunks = parsePatch(patch),
        )
}
