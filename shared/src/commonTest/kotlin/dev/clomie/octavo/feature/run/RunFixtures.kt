package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.JobRef
import kotlin.time.Instant

/** [names] のジョブが成功した実行。[failed] のジョブだけは失敗した */
internal fun testRun(
    vararg names: String,
    state: RunState = RunState.Passed,
    failed: Set<String> = emptySet(),
) = Run(
    ref = TestRun,
    workflow = "CI",
    number = 1,
    attempt = 1,
    lastAttempt = 1,
    title = "Modified",
    state = state,
    actor = Actor.Ghost,
    sha = "7be20d1",
    branch = "main",
    startedAt = Instant.DISTANT_PAST,
    jobs =
        names.mapIndexed { index, name ->
            Job(
                ref = JobRef(TestRun, index.toLong()),
                nodeId = name,
                name = name,
                workflow = "CI",
                attempt = 1,
                state = if (name in failed) RunState.Failed else RunState.Passed,
                startedAt = null,
                completedAt = null,
                steps = emptyList(),
            )
        },
)
