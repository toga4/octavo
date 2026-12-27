package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.github.shortCommit

/** 比べている 2 つの版と、コミット */
@Composable
internal fun ComparisonHeading(
    state: DiffUiState,
    subject: DiffSubject.Comparison,
    onOpen: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    val comparison = state.comparison ?: return
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 2.dp),
        ) {
            VersionName(subject.before, Modifier.weight(1f, fill = false))
            GlyphIcon(Glyph.Forward, "to", size = 14.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.4f)
            VersionName(subject.after, Modifier.weight(1f, fill = false))
            ChangeCount(state.files.sumOf { it.file.additions }, state.files.sumOf { it.file.deletions })
        }
        if (comparison.excludesBase) ExcludedBaseNote()
        if (subject.isDirect) {
            ComparedEnds(comparison.commits, onOpen)
        } else {
            AddedCommits(
                comparison.commits,
                comparison.omittedCommits,
                onOpen = { onOpen(CommitPage.Commit(it)) },
                onOpenAll = { onOpenInBrowser(subject.url) },
            )
        }
    }
}

/** PR の、続いたコミット。押すと、その 1 つだけの変更を見せる */
@Composable
internal fun RangeHeading(
    state: DiffUiState,
    picker: CommitPicker,
) = Column(Modifier.padding(vertical = 4.dp)) {
    AddedCommits(
        picker.commits.picked.map { ComparedCommit(it.sha, it.title) },
        omitted = 0,
        onOpen = { picker.onPick(CommitRange(it)) },
        onOpenAll = {},
    )
    if (state.comparison?.excludesBase == true) ExcludedBaseNote()
}

@Composable
private fun ExcludedBaseNote() =
    Text(
        "Files changed only by base updates are hidden",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = ScreenEdge, vertical = 2.dp),
    )

/** コミット・ブランチ・タグの名前。長い名前どうしは、残りの幅を分け合って末尾を省く */
@Composable
private fun VersionName(
    name: String,
    modifier: Modifier = Modifier,
) = Text(
    if (FullSha.matches(name)) name.shortCommit() else name,
    style = OctavoTheme.type.code(14.sp),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** 直接比べている、後と前のコミット */
@Composable
private fun ComparedEnds(
    commits: List<ComparedCommit>,
    onOpen: (CommitPage) -> Unit,
) = FactPanel {
    commits.zip(listOf("After", "Before")).forEach { (commit, side) ->
        CommitRow(commit, "$side ${commit.sha.shortCommit()}", onOpen = { onOpen(CommitPage.Commit(commit.sha)) })
    }
}

/** 後の版にだけあるコミット。多いときは、初めの数件だけを見せる */
@Composable
private fun AddedCommits(
    commits: List<ComparedCommit>,
    /** 多すぎて [commits] に含まれないコミットの数 */
    omitted: Int,
    onOpen: (sha: String) -> Unit,
    onOpenAll: () -> Unit,
) {
    if (commits.isEmpty()) return
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val shown = if (isOpen || commits.size <= MAX_COMMITS + 1) commits else commits.take(MAX_COMMITS)
    val rest = commits.size - shown.size + omitted
    FactPanel {
        shown.forEach { commit -> CommitRow(commit, commit.sha.shortCommit(), onOpen = { onOpen(commit.sha) }) }
        if (rest > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        // 初めに読んだコミットをすべて見せた後は、残りをブラウザで見せる
                        .clickable(role = Role.Button) { if (shown.size < commits.size) isOpen = true else onOpenAll() }
                        .heightIn(min = 35.dp)
                        .padding(start = 27.dp),
            ) { Text("Show $rest more", style = OctavoTheme.type.label, color = OctavoTheme.colors.subtle) }
        }
    }
}

@Composable
private fun CommitRow(
    commit: ComparedCommit,
    detail: String,
    onOpen: () -> Unit,
) = FactRow(
    Glyph.Commit,
    OctavoTheme.colors.subtle,
    commit.title,
    detail,
    onClick = onOpen,
)

private val FullSha = Regex("[0-9a-f]{40}")
private const val MAX_COMMITS = 5
