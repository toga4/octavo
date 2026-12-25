package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Balloon
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import io.ktor.http.encodeURLParameter

/** 理由を押したときに移る場所 */
internal sealed interface ReasonPlace {
    data object Checks : ReasonPlace

    data object Talk : ReasonPlace

    /** 概要の上のほうにある、レビュアーの行 */
    data object Reviewers : ReasonPlace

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
            Reason(Glyph.Running, "確認しています", page, isWaiting = true)
        }

        MergeBlocker.Queued -> {
            Reason(Glyph.Running, "順番を待っています", page, "merge queue", isWaiting = true)
        }

        MergeBlocker.Conflict -> {
            Reason(Glyph.Warning, "コンフリクト", ReasonPlace.Page("${pull.ref.url}/conflicts"))
        }

        is MergeBlocker.FailedChecks -> {
            Reason(Glyph.Passed, names.joinToString("、"), ReasonPlace.Checks)
        }

        is MergeBlocker.WaitingChecks -> {
            Reason(Glyph.Running, names.joinToString("、"), ReasonPlace.Checks)
        }

        MergeBlocker.ChangesRequested -> {
            Reason(Glyph.Person, "変更の要求", ReasonPlace.Reviewers)
        }

        is MergeBlocker.Approvals -> {
            Reason(Glyph.Person, if (given < required) "承認 $given/$required" else "承認待ち", ReasonPlace.Reviewers)
        }

        is MergeBlocker.Conversations -> {
            Reason(Glyph.Talk, "未解決 $unresolved", ReasonPlace.Talk)
        }

        MergeBlocker.Behind -> {
            Reason(Glyph.Commit, "${pull.base} の変更が入っていません", page)
        }

        is MergeBlocker.FrozenBase -> {
            Reason(Glyph.Forbidden, "${pull.base} を更新できません", pull.rulesPage, rules.joinToString("、"))
        }

        is MergeBlocker.OtherRules -> {
            Reason(Glyph.Forbidden, rules.joinToString("、"), pull.rulesPage)
        }

        MergeBlocker.Unexplained -> {
            Reason(Glyph.Forbidden, "GitHub が止めています", page)
        }
    }
}

/** base のブランチに掛かるルールの一覧 */
private val Pull.rulesPage: ReasonPlace
    get() {
        val branch = "refs/heads/$base".encodeURLParameter()
        return ReasonPlace.Page("https://github.com/${ref.owner}/${ref.repo}/rules?ref=$branch")
    }

/** マージできない理由を、マージのボタンの上に並べる。理由を押すと、その場所へ移る */
@Composable
internal fun BoxScope.MergeReasons(
    pull: Pull,
    onClose: () -> Unit,
    onOpenChecks: () -> Unit,
    onOpenTalk: () -> Unit,
    onShowReviewers: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = pull.merge ?: return
    // マージのボタンの中のアイコンを指す
    val tail =
        when {
            status.canBypass -> 82.dp
            pull.isMine -> 46.dp
            else -> 23.dp
        }
    Balloon("マージできない理由", tail, onClose, modifier) {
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
                        is ReasonPlace.Page -> onOpenInBrowser(reason.place.url)
                    }
                },
            )
        }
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
            modifier = Modifier.padding(top = 1.dp),
            tint = if (reason.isWaiting) colors.subtle else colors.removed,
            strokeWidth = 2.2f,
        )
        Column {
            Text(reason.text, style = body.copy(fontWeight = FontWeight.SemiBold))
            reason.detail?.let { Text(it, style = body.copy(fontSize = 12.sp), color = colors.subtle) }
        }
    }
}
