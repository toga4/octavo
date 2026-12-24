package dev.clomie.octavo.core.notes

import kotlin.test.Test
import kotlin.test.assertEquals

class FailureMessageTest {
    @Test
    fun formatsMessage() {
        val failures =
            listOf(
                FailedCheck(
                    name = "lint",
                    workflow = "CI",
                    excerpt = listOf("26:9 error: hanging", "32:21 error: too long"),
                    path = "ui/diff/DiffLine.kt",
                    line = 26,
                    url = "https://github.com/toga4/octavo/actions/runs/1/job/2",
                ),
                FailedCheck("scan", null, emptyList(), path = null, line = null, url = null),
            )

        assertEquals(
            """
            CI check `lint` failed in workflow `CI` at `ui/diff/DiffLine.kt` line 26:
            ```text
            26:9 error: hanging
            32:21 error: too long
            ```
            Log: https://github.com/toga4/octavo/actions/runs/1/job/2

            CI check `scan` failed:
            """.trimIndent(),
            failures.toMessage(),
        )
    }

    @Test
    fun namesFileWithoutLine() {
        val failure = FailedCheck("build", "CI", listOf("boom"), path = "a/B.kt", line = null, url = null)

        assertEquals(
            "CI check `build` failed in workflow `CI` at `a/B.kt`:\n```text\nboom\n```",
            listOf(failure).toMessage(),
        )
    }

    @Test
    fun fencesLogWithBackquotes() {
        val failure = FailedCheck("docs", null, listOf("```bash"), path = null, line = null, url = null)

        assertEquals("CI check `docs` failed:\n````text\n```bash\n````", listOf(failure).toMessage())
    }
}
