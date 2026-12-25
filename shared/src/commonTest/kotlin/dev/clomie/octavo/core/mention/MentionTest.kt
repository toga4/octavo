package dev.clomie.octavo.core.mention

import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.editor.EditorText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MentionTest {
    @Test
    fun findsNameBeforeCursor() {
        assertEquals(MentionDraft(0, ""), draftIn("@|"))
        assertEquals(MentionDraft(5, "ha-1"), draftIn("確認して @ha-1|"))
        // 日本語の直後の「@」も、GitHub はメンションとして扱う
        assertEquals(MentionDraft(4, "ha"), draftIn("確認して@ha|"))
        assertEquals(MentionDraft(0, "ha"), draftIn("@ha|na"))
    }

    @Test
    fun ignoresOtherText() {
        listOf("|", "hana|", "a@example|", "@hana |", "@hana さん|", "|@hana", "@@ha|").forEach {
            assertNull(draftIn(it), it)
        }
        assertNull(EditorText("@hana", TextRange(1, 3)).mentionDraft())
    }

    @Test
    fun completesName() {
        val text = EditorText("cc @haお願いします", TextRange(6))
        val expected = EditorText("cc @hana-k お願いします", TextRange(11))

        assertEquals(expected, text.mention(text.mentionDraft()!!, person("hana-k")))
        // 後ろに空白があれば、重ねない
        val spaced = EditorText("cc @ha お願いします", TextRange(6))
        assertEquals(expected, spaced.mention(spaced.mentionDraft()!!, person("hana-k")))
    }

    @Test
    fun ordersByRole() {
        val people =
            listOf(
                person("ritsu", "律"),
                person("aoi-s", "葵", Person.Role.Participant),
                person("ren-m", "蓮", Person.Role.Reviewer),
                person("hana-k", null, Person.Role.PullAuthor),
            )

        assertEquals(listOf("hana-k", "ren-m", "aoi-s", "ritsu"), people.candidatesFor("").map { it.login })
        assertEquals(listOf("ren-m", "ritsu"), people.candidatesFor("R").map { it.login })
        assertEquals(listOf("aoi-s"), people.candidatesFor("葵").map { it.login })
    }

    private fun draftIn(text: String): MentionDraft? {
        val cursor = text.indexOf('|')
        return EditorText(text.replace("|", ""), TextRange(cursor)).mentionDraft()
    }

    private fun person(
        login: String,
        name: String? = null,
        role: Person.Role? = null,
    ) = Person(login, name, avatarUrl = null, role)
}
