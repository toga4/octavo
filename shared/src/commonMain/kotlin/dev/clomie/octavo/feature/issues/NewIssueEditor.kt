package dev.clomie.octavo.feature.issues

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoicePills
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import dev.clomie.octavo.core.post.NewItemActions
import dev.clomie.octavo.core.post.NewItemEditor
import dev.clomie.octavo.core.post.NewItemText
import dev.clomie.octavo.core.repository.RepositoryLabel

/** 新しい Issue の雛形を選び、題名と本文を書く */
@Composable
internal fun NewIssueEditor(
    state: NewIssueUiState,
    size: EditorSize,
    onPerform: (NewIssueAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val templates = state.templates.orEmpty()
    NewItemEditor(
        NewItemText(state.draft.title, state.body, state.replaceCount),
        size,
        NewItemActions(
            onOpen = { onPerform(NewIssueAction.Open) },
            onWrite = { title, body -> onPerform(NewIssueAction.Write(title, body)) },
            onFindPeople = { onPerform(NewIssueAction.FindPeople(it)) },
            onCreate = { title, body -> onPerform(NewIssueAction.Create(title, body)) },
            onClose = onClose,
        ),
        createLabel = "Create issue",
        state.canCreate,
        state.people,
        state.progress.error,
        onRetry = ({ onPerform(NewIssueAction.Open) }).takeIf { state.templates == null },
        header = { Header(state, size, onPerform, onClose) },
        modifier,
    ) {
        // 選ぶと、本文を雛形に入れ替える
        if (templates.size > 1) {
            ChoicePills(
                templates,
                label = { it.name.ifEmpty { "Blank issue" } },
                isSelected = { it.name == state.template.name },
                onSelect = { onPerform(NewIssueAction.PickTemplate(it)) },
                Modifier.padding(end = 10.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun Header(
    state: NewIssueUiState,
    size: EditorSize,
    onPerform: (NewIssueAction) -> Unit,
    onClose: () -> Unit,
) {
    MeasuredBox { width ->
        EditorHeader(size, onClose, closeLabel = "Close") {
            if (state.canChangeRepository) {
                RepositoryButton(state, menuWidth = width - 12.dp, onPerform, Modifier.weight(1f))
            } else {
                // リポジトリの名前は、画面の上に見えている
                Text("New issue", style = OctavoTheme.type.label, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** Issue を作るリポジトリ。押すと、選ぶ一覧を開く */
@Composable
private fun RepositoryButton(
    state: NewIssueUiState,
    menuWidth: Dp,
    onPerform: (NewIssueAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val repository = state.draft.repository
    Box(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Choose a repository", role = Role.DropdownList) { isOpen = true }
                    .heightIn(min = 38.dp)
                    .padding(end = 8.dp),
        ) {
            GlyphIcon(Glyph.Repository, null, size = 15.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.2f)
            Text(
                repository?.toString() ?: REPOSITORY,
                style = OctavoTheme.type.label,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            MenuMark()
        }
        PickMenu(
            isOpen,
            Pick(
                picked = listOfNotNull(repository?.let(::RepositoryChoice)),
                choices = state.repositoryChoices,
                onFind = { onPerform(NewIssueAction.FindRepositories) },
                onPick = {
                    isOpen = false
                    onPerform(NewIssueAction.PickRepository(it.repository))
                },
            ),
            hint = REPOSITORY,
            menuWidth,
            onClose = { isOpen = false },
        ) { RepositoryLabel(it.repository, Modifier.weight(1f)) }
    }
}

private const val REPOSITORY = "Find a repository"
