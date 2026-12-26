package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ErrorBodyTest {
    @Test
    fun readsMessage() {
        assertEquals(
            "No ref found for: x",
            ErrorBody.reasonIn("""{"message": "No ref found for: x", "status": "422"}"""),
        )
        assertEquals("Conflict", ErrorBody.reasonIn("""{"details": {"message": "Conflict"}}"""))
    }

    /** `Validation Failed` だけでは、何を直せばよいか分からない */
    @Test
    fun prefersReasonToValidationFailed() {
        val reasons =
            mapOf(
                """"No pending deployment requests"""" to "No pending deployment requests",
                """["Name is taken", "Name is too long"]""" to "Name is taken\nName is too long",
                """[{"resource": "PullRequest", "code": "custom", "message": "No commits"}]""" to "No commits",
                """[{"resource": "Issue", "field": "title", "code": "missing_field"}]""" to "title: missing_field",
                "[]" to "Validation Failed",
                "null" to "Validation Failed",
                "{}" to "Validation Failed",
            )
        for ((errors, reason) in reasons) {
            assertEquals(reason, ErrorBody.reasonIn("""{"message": "Validation Failed", "errors": $errors}"""), errors)
        }
    }

    @Test
    fun ignoresUnknownBody() {
        for (body in listOf("", "<html>", "[]", "{}")) assertNull(ErrorBody.reasonIn(body), body)
    }
}
