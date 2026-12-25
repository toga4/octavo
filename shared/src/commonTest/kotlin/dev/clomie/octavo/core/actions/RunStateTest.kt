package dev.clomie.octavo.core.actions

import kotlin.test.Test
import kotlin.test.assertEquals

class RunStateTest {
    @Test
    fun readsEveryStatusOfGitHub() {
        val expected =
            mapOf(
                ("queued" to null) to RunState.Queued,
                ("requested" to null) to RunState.Queued,
                ("pending" to null) to RunState.Queued,
                ("in_progress" to null) to RunState.Running,
                ("waiting" to null) to RunState.Waiting,
                ("completed" to "success") to RunState.Passed,
                ("completed" to "neutral") to RunState.Passed,
                ("completed" to "failure") to RunState.Failed,
                ("completed" to "timed_out") to RunState.Failed,
                ("completed" to "startup_failure") to RunState.Failed,
                ("completed" to "cancelled") to RunState.Cancelled,
                ("completed" to "stale") to RunState.Cancelled,
                ("completed" to "skipped") to RunState.Skipped,
                // fork からの PR は、承認するまで動かない
                ("completed" to "action_required") to RunState.Waiting,
                ("completed" to "new_conclusion") to RunState.Failed,
            )

        assertEquals(expected, expected.mapValues { (key, _) -> RunState.of(key.first, key.second) })
    }
}
