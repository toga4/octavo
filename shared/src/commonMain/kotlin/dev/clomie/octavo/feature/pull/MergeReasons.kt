package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.design.Balloon
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SwitchMark
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.ItemRef
import io.ktor.http.encodeURLParameter

/** 理由を押したときに移る場所 */
internal sealed interface ReasonPlace {
    data object Checks : ReasonPlace

    data object Talk : ReasonPlace

    /** 概要の上のほうにある、レビュアーの行 */
    data object Reviewers : ReasonPlace

    /** 場所を移らずに、base の新しい変更を取り込む */
    data object Update : ReasonPlace

    data class Item(
        val ref: ItemRef,
    ) : ReasonPlace

    /** アプリに対応する画面が無い、GitHub のページ */
    data class Page(
        val url: String,
    ) : ReasonPlace
}

/** 吹き出しに見せる、理由の 1 行 */
internal class Reason(
    val glyph: Glyph,
    val text: String,
    val place: ReasonPlace,
    val detail: String? = null,
    /** 利用者が何もしなくても、待てば終わる */
    val isWaiting: Boolean = false,
)

internal fun MergeBlocker.toReason(pull: Pull): Reason {
    val page = ReasonPlace.Page(pull.ref.url)
    return when (this) {
        MergeBlocker.Checking -> {
            Reason(Glyph.Running, "Checking for merge conflicts", page, isWaiting = true)
        }

        MergeBlocker.Queued -> {
            Reason(Glyph.Running, "In the merge queue", page, isWaiting = true)
        }

        MergeBlocker.Conflict -> {
            Reason(Glyph.Warning, "Merge conflicts", ReasonPlace.Page("${pull.ref.url}/conflicts"))
        }

        is MergeBlocker.Downstack -> {
            val first = pulls.first()
            Reason(
                first.state.glyph,
                "Blocked by a downstack pull request",
                ReasonPlace.Item(first.ref),
                detail = "#${first.ref.number} ${first.title}",
            )
        }

        is MergeBlocker.FailedChecks -> {
            Reason(Glyph.Passed, names.joinToString(), ReasonPlace.Checks)
        }

        is MergeBlocker.WaitingChecks -> {
            toReason(pull.checks.held)
        }

        MergeBlocker.ChangesRequested -> {
            Reason(Glyph.Reviewer, "Changes requested", ReasonPlace.Reviewers)
        }

        is MergeBlocker.Approvals -> {
            Reason(Glyph.Reviewer, text, ReasonPlace.Reviewers)
        }

        is MergeBlocker.Conversations -> {
            Reason(Glyph.Talk, "Unresolved conversations: $unresolved", ReasonPlace.Talk)
        }

        MergeBlocker.Behind -> {
            pull.behindReason(page)
        }

        is MergeBlocker.FrozenBase -> {
            Reason(Glyph.Forbidden, "${pull.mergeBase} can't be updated", pull.rulesPage, rules.joinToString())
        }

        is MergeBlocker.OtherRules -> {
            Reason(Glyph.Forbidden, rules.joinToString(), pull.rulesPage)
        }

        MergeBlocker.Unexplained -> {
            Reason(Glyph.Forbidden, "Merging is blocked", page)
        }
    }
}

/** [held] は、人の承認を待っているワークフローの実行の数。承認するまで、チェックは始まらない */
private fun MergeBlocker.WaitingChecks.toReason(held: Int): Reason {
    val text = names.joinToString()
    return if (held == 0) {
        Reason(Glyph.Running, text, ReasonPlace.Checks)
    } else {
        Reason(Glyph.Clock, text, ReasonPlace.Checks, detail = "$held awaiting approval")
    }
}

private val MergeBlocker.Approvals.text: String
    get() = if (given < required) "Approvals $given/$required" else "Review required"

private fun Pull.behindReason(page: ReasonPlace): Reason {
    val text = "Out of date with $base"
    return if (headBranch.canUpdate) {
        Reason(Glyph.Commit, text, ReasonPlace.Update, detail = "Update branch")
    } else {
        Reason(Glyph.Commit, text, page)
    }
}

/** base のブランチに掛かるルールの一覧 */
private val Pull.rulesPage: ReasonPlace
    get() {
        val branch = "$BRANCH_PREFIX$mergeBase".encodeURLParameter()
        return ReasonPlace.Page("https://github.com/${ref.owner}/${ref.repo}/rules?ref=$branch")
    }

/** マージできない理由を、マージのボタンの上に並べる。理由を押すと、その場所へ移る。その下で、条件がそろったときのマージを予約できる */
@Composable
internal fun BoxScope.MergeReasons(
    pull: Pull,
    merging: Merging,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onShowReviewers: () -> Unit,
    onOpenItem: (ItemRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = pull.merge ?: return
    val onClose = { onPerform(MergeAction.Leave) }
    Balloon("Why merging is blocked", onClose, modifier) {
        status.blockers.forEach { blocker ->
            val reason = blocker.toReason(pull)
            ReasonRow(
                reason,
                onClick = {
                    onClose()
                    when (reason.place) {
                        ReasonPlace.Checks -> onOpenChecks()
                        ReasonPlace.Talk -> onOpenTalk()
                        ReasonPlace.Reviewers -> onShowReviewers()
                        ReasonPlace.Update -> onPerform(BranchAction.Update(UpdateMethod.Merge))
                        is ReasonPlace.Item -> onOpenItem(reason.place.ref)
                        is ReasonPlace.Page -> onOpenInBrowser(reason.place.url)
                    }
                },
            )
        }
        status.autoMerge?.let {
            HorizontalDivider(Modifier.padding(top = 4.dp), color = OctavoTheme.colors.line)
            AutoMergeRow(it, status, merging, onPerform)
        }
    }
}

/** 条件がそろったらマージする予約の切り替え。予約する前は、マージの方法も選べる */
@Composable
private fun AutoMergeRow(
    autoMerge: AutoMerge,
    status: MergeStatus,
    merging: Merging,
    onPerform: (PullAction) -> Unit,
) {
    val method = if (autoMerge.isOn) autoMerge.method else merging.methodFor(status)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(autoMerge.isOn, enabled = autoMerge.canChange, role = Role.Switch) {
                    onPerform(MergeAction.SetAutoMerge(it))
                }.heightIn(min = 44.dp)
                .padding(start = 12.dp, end = 14.dp),
    ) {
        GlyphIcon(
            Glyph.Clock,
            contentDescription = null,
            tint = if (autoMerge.isOn) OctavoTheme.colors.added else OctavoTheme.colors.subtle,
            strokeWidth = 2.2f,
        )
        Text(
            method.autoLabel,
            style = OctavoTheme.type.body.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f).padding(start = 10.dp),
        )
        if (!autoMerge.isOn && status.methods.size > 1) {
            MergeMethodMenu(
                status.methods,
                method,
                onSelect = { onPerform(MergeAction.ChooseMethod(it)) },
                tint = OctavoTheme.colors.subtle,
            )
        }
        SwitchMark(autoMerge.isOn, Modifier.padding(start = 14.dp))
    }
}

@Composable
private fun ReasonRow(
    reason: Reason,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val body = OctavoTheme.type.body
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(start = 12.dp, top = 9.dp, end = 14.dp, bottom = 8.dp),
    ) {
        GlyphIcon(
            reason.glyph,
            contentDescription = null,
            modifier = Modifier.centerOnFirstLine(body, 16.dp),
            tint = if (reason.isWaiting) colors.subtle else colors.removed,
            strokeWidth = 2.2f,
        )
        Column {
            Text(reason.text, style = body.copy(fontWeight = FontWeight.SemiBold))
            // 押すとその場で変えるものは、場所を移るものと見分けられるように、リンクの色にする
            val color = if (reason.place == ReasonPlace.Update) colors.accent else colors.subtle
            reason.detail?.let { Text(it, style = body.copy(fontSize = 12.sp), color = color) }
        }
    }
}
