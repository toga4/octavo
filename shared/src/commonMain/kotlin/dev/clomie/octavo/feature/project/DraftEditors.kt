package dev.clomie.octavo.feature.project

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.post.NewItemActions
import dev.clomie.octavo.core.post.NewItemEditor
import dev.clomie.octavo.core.post.NewItemText
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.Writing

/** Project [projectId] に足す下書きを書く。Project には、メンションの候補を探すリポジトリが無い */
@Composable
internal fun NewDraftEditor(
    state: NewDraftUiState,
    projectId: String,
    size: EditorSize,
    onPerform: (NewDraftAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = NewItemEditor(
    NewItemText(state.draft.title, state.draft.body, state.replaceCount),
    size,
    NewItemActions(
        onOpen = { onPerform(NewDraftAction.Open) },
        onWrite = { title, body -> onPerform(NewDraftAction.Write(title, body)) },
        onFindPeople = {},
        onCreate = { title, body -> onPerform(NewDraftAction.Create(projectId, title, body)) },
        onClose = onClose,
    ),
    createLabel = "Add draft",
    state.canCreate,
    people = emptyList(),
    state.progress.error,
    onRetry = null,
    header = {
        EditorHeader(size, onClose, closeLabel = "Close") {
            Text("New draft", style = OctavoTheme.type.label, modifier = Modifier.weight(1f))
        }
    },
    modifier,
)

/** 選んだ下書きの、題名と本文を書き換える */
@Composable
internal fun DraftEditor(
    state: ProjectUiState,
    writing: Writing,
    size: EditorSize,
    onPerform: (ProjectAction) -> Unit,
) {
    val to = writing.to as? Recipient.Source ?: return
    writing.Draft(to) {
        SourceEditor(
            to.body,
            state.opened,
            writing,
            size,
            canSave = !state.progress.isChanging,
            onPerform = { onPerform(ProjectAction.Edit(it)) },
            people = emptyList(),
            onFindPeople = {},
        )
    }
}
