package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.github.CheckNode

/** Actions の実行・ジョブと同じアイコンと色 */
internal fun CheckNode.Result.look(colors: OctavoColors): StateLook =
    when (this) {
        CheckNode.Result.Passed -> RunState.Passed
        CheckNode.Result.Failed -> RunState.Failed
        CheckNode.Result.Running -> RunState.Running
        CheckNode.Result.Skipped -> RunState.Skipped
        CheckNode.Result.Cancelled -> RunState.Cancelled
    }.look(colors)
