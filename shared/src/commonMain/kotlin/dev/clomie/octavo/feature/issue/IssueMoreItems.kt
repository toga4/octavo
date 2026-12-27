package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.item.moreItems
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import dev.clomie.octavo.core.repository.RepositoryLabel

/** Issue の画面の「More」に並べる操作 */
internal fun moreItems(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
): List<MoreItem> =
    issue.controls.moreItems { onPerform(IssueAction.Control(it)) } +
        listOfNotNull(
            MoreItem("Transfer issue", Glyph.Forward) { isOpen, onClose ->
                TransferPanel(isOpen, state, onPerform, onClose)
            }.takeIf { issue.canTransfer },
            MoreItem("Delete issue", Glyph.Trash, isDangerous = true) { isOpen, onClose ->
                ConfirmMenu(
                    isOpen,
                    "The issue and all of its comments will be gone for good.",
                    "Delete issue",
                    Glyph.Trash,
                    onClose,
                    onConfirm = { onPerform(IssueAction.Delete) },
                    isDangerous = true,
                    enabled = !state.progress.isChanging,
                )
            }.takeIf { issue.canDelete },
        )

/** 移す先を選ぶ一覧。選ぶと、同じ場所で、もう一度押して確かめる */
@Composable
private fun TransferPanel(
    isOpen: Boolean,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
    onClose: () -> Unit,
) {
    var chosen by remember { mutableStateOf<TransferTarget?>(null) }
    PickMenu(
        isOpen && chosen == null,
        Pick(
            picked = emptyList(),
            choices = state.targetChoices,
            onFind = { onPerform(IssueAction.FindTargets) },
            onPick = { chosen = it },
        ),
        hint = "Find a repository",
        width = 288.dp,
        onClose,
    ) { RepositoryLabel(it.repository, Modifier.weight(1f)) }
    val target = chosen
    ConfirmMenu(
        isOpen && target != null,
        "Labels and milestones missing in ${target?.repository?.name} will be dropped.",
        "Transfer to ${target?.repository}",
        Glyph.Forward,
        onClose = {
            chosen = null
            onClose()
        },
        onConfirm = { if (target != null) onPerform(IssueAction.Transfer(target)) },
        enabled = !state.progress.isChanging,
    )
}
