package dev.clomie.octavo

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** テストの GitHub が、実際の GitHub と同じように、誤った問い合わせを断ることを確かめる */
class GraphQlCheckTest {
    @Test
    fun acceptsValidQuery() = assertEquals(emptyList(), problemsOf("{ viewer { login } }"))

    @Test
    fun findsUnknownField() {
        assertContains(problemsOf("{ viewer { nickname } }").single(), "nickname")
    }

    /** 利用者だけの一覧に、bot 向けの項目を書いた */
    @Test
    fun findsFragmentOfOtherType() {
        assertContains(problemsOf("{ viewer { login ... on Bot { login } } }").single(), "Bot")
    }

    @Test
    fun findsWrongInput() {
        val mutation = "mutation(\$input: AddStarInput!) { addStar(input: \$input) { clientMutationId } }"

        assertEquals(emptyList(), problemsOf(mutation, "starrableId"))
        assertContains(problemsOf(mutation, "id").single(), "'id'")
    }

    private fun problemsOf(
        query: String,
        inputField: String? = null,
    ) = GitHubSchema.problemsOf(
        buildJsonObject {
            put("query", query)
            if (inputField != null) putJsonObject("variables") { putJsonObject("input") { put(inputField, "1") } }
        },
    )
}
