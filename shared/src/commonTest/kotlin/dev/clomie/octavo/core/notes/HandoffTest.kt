package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals

class HandoffTest {
    private val note =
        Note(1, PullRequestRef("toga4", "octavo", 42), "a.kt", DiffSide.After, 3, 3, listOf("val a = 1"), "直して")
    private val failure = FailedCheck("lint", "CI", listOf("boom"), path = null, line = null, url = null)
    private val handoff = Handoff(listOf(note), listOf(failure))

    @Test
    fun putsNotesBeforeFailures() {
        val notes = "In `a.kt` at line 3:\n```kt\nval a = 1\n```\n直して"
        val failures = "CI check `lint` failed in workflow `CI`:\n```text\nboom\n```"

        assertEquals("$notes\n\n$failures", handoff.toMessage())
        assertEquals(notes, handoff.without(Handoff.Part.Failures).toMessage())
        assertEquals(failures, handoff.without(Handoff.Part.Notes).toMessage())
    }

    @Test
    fun countsEveryPart() {
        assertEquals(2, handoff.count)
        assertEquals(setOf(1), handoff.noteIds)
        assertEquals(1, handoff.without(Handoff.Part.Notes).count)
        assertEquals(emptySet(), handoff.without(Handoff.Part.Notes).noteIds)
    }
}
