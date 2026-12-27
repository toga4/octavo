package dev.clomie.octavo.feature.discussions

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoicePills
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.post.NewItemActions
import dev.clomie.octavo.core.post.NewItemEditor
import dev.clomie.octavo.core.post.NewItemText

/** 新しい Discussion のカテゴリを選び、題名と本文を書く */
@Composable
internal fun NewDiscussionEditor(
    state: NewDiscussionUiState,
    size: EditorSize,
    onPerform: (NewDiscussionAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = NewItemEditor(
    NewItemText(state.draft.title, state.draft.body, state.replaceCount),
    size,
    NewItemActions(
        onOpen = { onPerform(NewDiscussionAction.Open) },
        onWrite = { title, body -> onPerform(NewDiscussionAction.Write(title, body)) },
        onFindPeople = { onPerform(NewDiscussionAction.FindPeople(it)) },
        onCreate = { title, body -> onPerform(NewDiscussionAction.Create(title, body)) },
        onClose = onClose,
    ),
    createLabel = "Create discussion",
    state.canCreate,
    state.people,
    state.progress.error,
    onRetry = ({ onPerform(NewDiscussionAction.Open) }).takeIf { state.categories == null },
    header = {
        EditorHeader(size, onClose, closeLabel = "Close") {
            // リポジトリの名前は、画面の上に見えている
            Text("New discussion", style = OctavoTheme.type.label, modifier = Modifier.weight(1f))
        }
    },
    modifier,
) {
    ChoicePills(
        state.categories.orEmpty(),
        label = { "${it.emoji} ${it.name}" },
        isSelected = { it.id == state.draft.category },
        onSelect = { onPerform(NewDiscussionAction.PickCategory(it)) },
        Modifier.padding(end = 10.dp, bottom = 8.dp),
    )
}
