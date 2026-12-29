package dev.clomie.octavo.feature.branches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.listing.SubtleText
import dev.clomie.octavo.core.text.countText
import kotlin.time.Instant

/** ブランチの一覧の 1 行。[detail] は、読むまでと、読めないときに null になる */
@Composable
internal fun BranchRow(
    branch: Branch,
    detail: BranchDetail?,
    now: Instant,
    onClick: () -> Unit,
    menu: @Composable () -> Unit,
) = ListRow(
    time = branch.committedAt,
    now = now,
    onClick = onClick,
    icon = { Avatar(branch.author, Modifier.centerOnFirstLine(OctavoTheme.type.item, 18.dp)) },
    title = {
        // 同じ人のブランチは、初めが同じ名前になりやすいため、後ろも見せる
        Text(
            branch.name,
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    },
    end = menu,
) {
    if (branch.isDefault) SubtleText("Default")
    if (detail != null) {
        CountMark(Glyph.ArrowUp, "${countText(detail.ahead, "commit")} ahead", "${detail.ahead}")
        CountMark(Glyph.ArrowDown, "${countText(detail.behind, "commit")} behind", "${detail.behind}")
        detail.pull?.let { PullMark(it) }
    }
}

@Composable
private fun PullMark(pull: BranchPull) =
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${pull.state.name} pull request #${pull.ref.number}"
            },
    ) {
        GlyphIcon(
            pull.state.glyph,
            null,
            size = 12.dp,
            tint = pull.state.color(OctavoTheme.colors),
            strokeWidth = 2.4f,
        )
        SubtleText("#${pull.ref.number}")
    }

/** 詳細を読むまでは、開いている PR があるかが分からないため、PR の行と消す行を並べない */
@Composable
internal fun BranchMenu(
    branch: Branch,
    state: BranchesUiState,
    onPerform: (BranchesAction) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    onNewPull: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    val detail = state.details[branch.id]
    val pull = detail?.pull
    val canChange = state.list?.canWrite == true && detail != null && pull?.isOpen != true
    val canOpenPull = canChange && detail.ahead > 0
    MoreMenu(
        listOfNotNull(
            pull?.let { MoreItem("Pull request #${it.ref.number}", it.state.glyph) { onOpenPull(it.ref) } },
            if (canOpenPull) MoreItem("New pull request", Glyph.Open) { onNewPull(branch.name) } else null,
            MoreItem("Copy branch name", Glyph.Copy) { onCopy(branch.name) },
            if (canChange) deleteItem(branch, detail, state, onPerform) else null,
        ),
        name = "Branch menu for ${branch.name}",
        glyphSize = 16.dp,
        tint = OctavoTheme.colors.subtle,
    )
}

private fun deleteItem(
    branch: Branch,
    detail: BranchDetail,
    state: BranchesUiState,
    onPerform: (BranchesAction) -> Unit,
) = MoreItem("Delete branch", Glyph.Trash, isDangerous = true) { isOpen, onClose ->
    val commits = if (detail.unmerged == 1) "1 commit that isn't" else "${detail.unmerged} commits that aren't"
    ConfirmMenu(
        isOpen,
        if (detail.unmerged > 0) {
            "This branch has $commits in ${state.list?.defaultBranch}."
        } else {
            "The branch will be gone from GitHub."
        },
        "Delete branch",
        Glyph.Trash,
        onClose,
        onConfirm = { onPerform(BranchesAction.Delete(branch)) },
        isDangerous = true,
        enabled = !state.progress.isChanging,
    )
}
