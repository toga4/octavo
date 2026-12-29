package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.item.moreItems

/** PR の画面の「More」に並べる操作 */
internal fun moreItems(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    /** 書きかけのレビューを送るか捨てる画面を開く */
    onFinishReview: () -> Unit,
): List<MoreItem> =
    listOfNotNull(MoreItem("Finish your review", Glyph.Reviewer, onFinishReview).takeIf { pull.hasPendingReview }) +
        pull.controls.moreItems { onPerform(PullAction.Control(it)) } +
        listOfNotNull(
            MoreItem("Update branch", Glyph.Reload) { isOpen, onClose ->
                ChoiceMenu(
                    isOpen,
                    UpdateMethod.entries.map { MenuChoice(it, it.label) },
                    onClose,
                    onSelect = { onPerform(BranchAction.Update(it)) },
                )
            }.takeIf { pull.headBranch.canUpdate },
            MoreItem("Delete branch", Glyph.Trash) { onPerform(BranchAction.Delete) }
                .takeIf { pull.headBranch.canDelete },
            MoreItem("Restore branch", Glyph.Branch) { onPerform(BranchAction.Restore) }
                .takeIf { pull.headBranch.canRestore },
            MoreItem("Revert", Glyph.Undo) { isOpen, onClose ->
                ConfirmMenu(
                    isOpen,
                    "Opens a new pull request that undoes these changes.",
                    "Create revert pull request",
                    Glyph.Undo,
                    onClose,
                    onConfirm = { onPerform(RevertAction.Create) },
                    enabled = !state.progress.isChanging,
                )
            }.takeIf { pull.canRevert },
        )
