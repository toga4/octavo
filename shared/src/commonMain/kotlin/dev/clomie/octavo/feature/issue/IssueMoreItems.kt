package dev.clomie.octavo.feature.issue

import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.item.moreItems
import dev.clomie.octavo.core.pick.ConfirmedPickMenu
import dev.clomie.octavo.core.pick.PickConfirmation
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
                ConfirmedPickMenu(
                    isOpen,
                    current = null,
                    choices = state.targetChoices,
                    onFind = { onPerform(IssueAction.FindTargets) },
                    hint = "Find a repository",
                    PickConfirmation(
                        Glyph.Forward,
                        message = { "Labels and milestones missing in ${it.repository.name} will be dropped." },
                        label = { "Transfer to ${it.repository}" },
                        enabled = !state.progress.isChanging,
                    ),
                    onClose,
                    onConfirm = { onPerform(IssueAction.Transfer(it)) },
                ) { RepositoryLabel(it.repository, Modifier.weight(1f)) }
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
