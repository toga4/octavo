package dev.clomie.octavo.core.issue

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook

/** 円の中の弧の長さで、作業の進み具合を示す */
private val IssueStatus.Stage.glyph: Glyph
    get() =
        when (this) {
            IssueStatus.Stage.Draft -> Glyph.DottedCircle
            IssueStatus.Stage.Backlog -> Glyph.Issue
            IssueStatus.Stage.Planned -> Glyph.IssuePlanned
            IssueStatus.Stage.Started -> Glyph.IssueStarted
            IssueStatus.Stage.Finishing -> Glyph.IssueFinishing
            IssueStatus.Stage.Completed -> Glyph.Passed
            IssueStatus.Stage.Dropped -> Glyph.SlashedCircle
            IssueStatus.Stage.Duplicate -> Glyph.IssueDuplicate
        }

/** GitHub と同じ色分け。完了は、マージした PR と同じ紫にする */
private fun IssueStatus.Stage.color(colors: OctavoColors): Color =
    when (this) {
        IssueStatus.Stage.Draft, IssueStatus.Stage.Dropped, IssueStatus.Stage.Duplicate -> colors.subtle

        IssueStatus.Stage.Completed -> colors.done

        IssueStatus.Stage.Backlog,
        IssueStatus.Stage.Planned,
        IssueStatus.Stage.Started,
        IssueStatus.Stage.Finishing,
        -> colors.added
    }

/** Issue の状態を示すアイコンと色。状態の札・メニュー・一覧の行が同じものを使う */
fun IssueStatus.look(colors: OctavoColors): StateLook = StateLook(name, stage.glyph, stage.color(colors))
