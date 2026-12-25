package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals

class NotesTest {
    private val pull = PullRequestRef("toga4", "octavo", 42)

    @Test
    fun formatsMessage() {
        val notes =
            Notes()
                .add(pull, "head", "src/Line.kt", anchor(12, listOf("  val a = 1", "", "  val b = 2")), " まとめて。\n")
                .add(pull, "head", "Makefile", anchor(3, listOf("build:"), DiffSide.Before), "消さないで。")

        assertEquals(
            """
            In `src/Line.kt` at lines 12-14:
            ```kt
              val a = 1

              val b = 2
            ```
            まとめて。

            In `Makefile` at line 3 (before changes):
            ```
            build:
            ```
            消さないで。
            """.trimIndent(),
            notes.of(pull).toMessage(),
        )
    }

    @Test
    fun fencesCodeWithBackquotes() {
        val message = Notes().add(pull, "head", "README.md", anchor(1, listOf("```bash")), "直して").items.toMessage()

        assertEquals("In `README.md` at line 1:\n````md\n```bash\n````\n直して", message)
    }

    @Test
    fun shortensLongCode() {
        val message = Notes().add(pull, "head", "a.kt", anchor(1, (1..45).map { "l$it" }), "直して").items.toMessage()

        assertEquals("l40\n… (5 more lines)\n```\n直して", message.substringAfter("l39\n"))
    }

    @Test
    fun keepsHandedNotes() {
        val notes =
            Notes()
                .add(pull, "head", "a.kt", anchor(1, listOf("a")), "1 つ目")
                .add(pull, "head", "a.kt", anchor(2, listOf("b")), "2 つ目")
        val first = notes.items.first()

        val handed = notes.hand(setOf(first.id))

        assertEquals(listOf(true, false), handed.items.map { it.isHanded })
        assertEquals(listOf("2 つ目"), handed.remove(first.id).items.map { it.text })
    }

    @Test
    fun ignoresCaseOfRepository() {
        val notes = Notes().add(PullRequestRef("Toga4", "Octavo", 42), "head", "a.kt", anchor(1, listOf("a")), "直して")

        assertEquals(1, notes.of(pull).size)
        assertEquals(0, notes.of(pull.copy(number = 43)).size)
    }

    private fun anchor(
        start: Int,
        code: List<String>,
        side: DiffSide = DiffSide.After,
    ) = NoteAnchor(side, start, start + code.size - 1, code)
}
