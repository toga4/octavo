package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.post.NewItemLayout

/** Issue の [list] の下に、新しい Issue を書く欄を置く */
@Composable
internal fun NewIssueLayout(
    state: NewIssueUiState,
    /** 新しい Issue を書いている */
    isWriting: Boolean,
    onPerform: (NewIssueAction) -> Unit,
    onWrite: (Boolean) -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable () -> Unit,
) = NewItemLayout(
    state.created,
    isWriting,
    onWrite,
    onOpen = {
        onPerform(NewIssueAction.Opened)
        onOpenIssue(it)
    },
    editor = { size, inner -> NewIssueEditor(state, size, onPerform, onClose = { onWrite(false) }, inner) },
    modifier,
    list,
)
