package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.checks.ChecksLine
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import kotlin.time.Instant

/** コミットの番号。押すと、省かない番号をコピーする */
@Composable
internal fun CommitNumber(
    sha: String,
    onCopy: (String) -> Unit,
) {
    if (sha.isEmpty()) return
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clickable(onClickLabel = "Copy commit SHA", role = Role.Button) { onCopy(sha) }
                .heightIn(min = 40.dp)
                .padding(horizontal = 8.dp),
    ) {
        Text(sha.shortCommit(), style = OctavoTheme.type.code(12.sp), color = colors.accent, maxLines = 1)
        GlyphIcon(Glyph.Copy, null, size = 12.dp, tint = colors.accent)
    }
}

/** コミットの題名と文・書いた人・CI の結果と、このコミットを含む PR・親のコミット */
@Composable
internal fun CommitHeading(
    state: DiffUiState,
    /** 上の見出しが PR のものなら、番号をここに置く。題名は、見るコミットを選ぶ行にある */
    isInPull: Boolean,
    onOpen: (CommitPage) -> Unit,
    onCopy: (String) -> Unit,
    markdownActions: MarkdownActions,
    now: Instant,
) {
    val commit = state.commit
    // PR の中では、上に見るコミットを選ぶ行があるため、間を空ける
    Column(Modifier.padding(top = if (isInPull) 8.dp else 0.dp, bottom = 8.dp)) {
        Column(Modifier.padding(horizontal = ScreenEdge)) {
            if (!isInPull) ScreenTitle(state.title)
            if (state.showsOnlyTitle && state.progress.isLoading) LoadingRow()
            if (commit == null) return@Column
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IdentityLine(commit.author, commit.committedAt, now, Modifier.weight(1f)) {}
                if (isInPull) CommitNumber(state.headCommit, onCopy)
                ChangeCount(state.files.sumOf { it.file.additions }, state.files.sumOf { it.file.deletions })
            }
            if (commit.message.isNotEmpty()) {
                MarkdownView(commit.message, markdownActions, Modifier.padding(top = 2.dp, bottom = 8.dp))
            }
        }
        if (commit != null && state.subject is DiffSubject.Commit) CommitFacts(commit, state.subject, onOpen)
    }
}

/** CI の結果と、このコミットを含む PR・親のコミット */
@Composable
private fun CommitFacts(
    commit: CommitDetail,
    subject: DiffSubject.Commit,
    onOpen: (CommitPage) -> Unit,
) {
    val colors = OctavoTheme.colors
    // PR の中から開いたときは、戻るとその PR が出る
    val pulls = commit.pulls.filterNot { subject.pull?.isSameAs(it.ref) == true }
    if (commit.checks.isEmpty && pulls.isEmpty() && commit.parents.isEmpty()) return
    FactPanel {
        if (!commit.checks.isEmpty) {
            val tint =
                when {
                    commit.checks.failed.isNotEmpty() -> colors.removed
                    commit.checks.isPassed -> colors.added
                    else -> colors.subtle
                }
            val onOpenChecks = { onOpen(CommitPage.Checks(subject.sha)) }
            ChecksLine(commit.checks, tint, failure = colors.removed, Modifier.clickable(onClick = onOpenChecks))
        }
        pulls.forEach { pull ->
            FactRow(
                pull.state.glyph,
                pull.state.color(colors),
                pull.title,
                "#${pull.ref.number}",
                onClick = { onOpen(CommitPage.Pull(pull.ref)) },
            )
        }
        commit.parents.forEach { parent ->
            FactRow(
                Glyph.Commit,
                colors.subtle,
                parent.title,
                "Parent ${parent.sha.shortCommit()}",
                onClick = { onOpen(CommitPage.Commit(parent.sha)) },
            )
        }
    }
}
