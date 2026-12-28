package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.code.RefLabel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.ConfirmedPickMenu
import dev.clomie.octavo.core.pick.PickConfirmation

/** マージの向きと、変更の量 */
@Composable
internal fun BranchLine(
    pull: Pull,
    state: PullUiState,
    onCopy: (String) -> Unit,
    onPerform: (PullAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = OctavoTheme.type.code(12.sp, FontWeight.Medium)
    val isDeleted = pull.headBranch.id == null
    BranchRow {
        // 長い名前どうしは、残りの幅を分け合って末尾を省く
        BaseBranch(pull, state, onPerform, Modifier.weight(1f, fill = false))
        GlyphIcon(Glyph.Into, "from", size = 13.dp, tint = colors.subtle, strokeWidth = 2.4f)
        BranchName(
            pull.head,
            if (isDeleted) colors.subtle else colors.accent,
            Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = "Copy branch name", role = Role.Button) { onCopy(pull.head) },
            isDeleted,
        ) {
            GlyphIcon(
                Glyph.Copy,
                null,
                size = 12.dp,
                tint = if (isDeleted) colors.subtle else colors.accent,
                strokeWidth = 2.2f,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.File, "Files changed", size = 12.dp, tint = colors.subtle, strokeWidth = 2.2f)
                Text("${pull.changedFiles}", style = count, color = colors.subtle, maxLines = 1)
            }
            Text("+${pull.additions}", style = count, color = colors.added, maxLines = 1)
            Text("-${pull.deletions}", style = count, color = colors.removed, maxLines = 1)
        }
    }
}

/** マージする先のブランチ。変えられれば、押すと選ぶ一覧を開く */
@Composable
private fun BaseBranch(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    val color = if (pull.isBaseFrozen) colors.removed else colors.subtle
    val opening =
        if (pull.canSetBase) {
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = "Change base branch", role = Role.DropdownList) { isOpen = true }
        } else {
            Modifier
        }
    Box(modifier) {
        BranchName(pull.base, color, opening) {
            if (pull.isBaseFrozen) {
                GlyphIcon(Glyph.Forbidden, "Updates are blocked", size = 12.dp, tint = color, strokeWidth = 2.6f)
            }
            if (pull.canSetBase) MenuMark(tint = color)
        }
        ConfirmedPickMenu(
            isOpen,
            current = RefChoice(pull.base, isTag = false),
            state.baseChoices,
            onFind = { onPerform(BranchAction.FindBases(it)) },
            hint = "Find a branch",
            PickConfirmation(
                Glyph.Into,
                message = { "Commits and changes will be compared with ${it.name}. Comments may become outdated." },
                label = { "Change base to ${it.name}" },
                enabled = !state.progress.isChanging,
            ),
            onClose = { isOpen = false },
            onConfirm = { onPerform(BranchAction.SetBase(it.name)) },
        ) { RefLabel(it, Modifier.weight(1f)) }
    }
}

/** ブランチと変更の量を並べる枠 */
@Composable
internal fun BranchRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth().padding(top = 2.dp, bottom = 7.dp),
    content = content,
)

@Composable
internal fun BranchName(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    /** 消したブランチの名前には、線を引く */
    isDeleted: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .background(OctavoTheme.colors.surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            name,
            style = OctavoTheme.type.metaCode.copy(textDecoration = TextDecoration.LineThrough.takeIf { isDeleted }),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing()
    }
}
