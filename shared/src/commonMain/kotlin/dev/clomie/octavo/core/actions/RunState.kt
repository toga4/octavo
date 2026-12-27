package dev.clomie.octavo.core.actions

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook

/** GitHub Actions の実行・ジョブ・ステップの状態 */
enum class RunState(
    /** GitHub が実行の一覧を絞るときの名前 */
    internal val key: String,
) {
    /** 動かすマシンか、前のジョブを待っている */
    Queued("queued"),
    Running("in_progress"),

    /** 人の承認を待っている */
    Waiting("waiting"),
    Passed("success"),
    Failed("failure"),
    Cancelled("cancelled"),
    Skipped("skipped"),
    ;

    /** 時間が経つか、人が承認すると変わる */
    val isActive: Boolean get() = this == Queued || this == Running || this == Waiting

    companion object {
        /** REST API の [status] と [conclusion] が表す状態。知らない結果は、見落とさないように失敗として見せる */
        fun of(
            status: String?,
            conclusion: String?,
        ): RunState =
            when (status) {
                "completed" -> ofConclusion(conclusion)
                "in_progress" -> Running
                "waiting" -> Waiting
                else -> Queued
            }

        private fun ofConclusion(conclusion: String?): RunState =
            when (conclusion) {
                "success", "neutral" -> Passed
                "skipped" -> Skipped
                "cancelled", "stale" -> Cancelled
                "action_required" -> Waiting
                else -> Failed
            }
    }
}

/** 一覧・実行・ジョブ・ステップで、同じアイコンと色を使う */
fun RunState.look(colors: OctavoColors): StateLook =
    when (this) {
        RunState.Queued -> StateLook("Queued", Glyph.DottedCircle, colors.subtle)
        RunState.Running -> StateLook("In progress", Glyph.Running, colors.subtle)
        RunState.Waiting -> StateLook("Waiting", Glyph.Clock, colors.accent)
        RunState.Passed -> StateLook("Success", Glyph.Check, colors.added)
        RunState.Failed -> StateLook("Failure", Glyph.Close, colors.removed)
        RunState.Cancelled -> StateLook("Cancelled", Glyph.SlashedCircle, colors.subtle)
        RunState.Skipped -> StateLook("Skipped", Glyph.Minus, colors.subtle)
    }

/** 札の背景の色。人が対応するものと結果だけを目立たせる */
fun RunState.badgeColor(colors: OctavoColors): Color =
    when (this) {
        RunState.Waiting, RunState.Passed, RunState.Failed -> look(colors).color
        RunState.Queued, RunState.Running, RunState.Cancelled, RunState.Skipped -> colors.line
    }
