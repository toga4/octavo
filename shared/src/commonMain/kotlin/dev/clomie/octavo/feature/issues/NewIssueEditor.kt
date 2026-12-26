package dev.clomie.octavo.feature.issues

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import dev.clomie.octavo.core.post.TitleField
import dev.clomie.octavo.core.post.WritingPanel

/** 新しい Issue の題名と本文を書く。閉じても、書きかけは端末に残る */
@Composable
internal fun NewIssueEditor(
    state: NewIssueUiState,
    size: EditorSize,
    onPerform: (NewIssueAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = rememberTextFieldState(state.draft.title)
    val body = rememberTextFieldState(state.body)
    val focus = remember { FocusRequester() }
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(state.replaceCount) {
        title.replaceWith(state.draft.title)
        body.replaceWith(state.body)
    }
    LaunchedEffect(title, body) {
        currentOnPerform(NewIssueAction.Open)
        snapshotFlow { NewIssueAction.Write("${title.text}", "${body.text}") }.collect { currentOnPerform(it) }
    }
    Column(modifier) {
        state.progress.error?.let { error ->
            // 作れなかったときは、送るボタンをもう一度押す
            ErrorRow(error, onRetry = ({ onPerform(NewIssueAction.Open) }).takeIf { state.templates == null })
        }
        WritingPanel(
            draft = body,
            header = { Header(state, size, onPerform, onClose) },
            size = size,
            onBack = onClose,
            people = state.people,
            onFindPeople = { onPerform(NewIssueAction.FindPeople(it)) },
            button = {
                PillButton(
                    onClick = { onPerform(NewIssueAction.Create("${title.text}", "${body.text}")) },
                    enabled = state.canCreate && title.text.isNotBlank(),
                    minHeight = 34.dp,
                ) { GlyphIcon(Glyph.Send, "Issue を作る", size = 17.dp, strokeWidth = 2.2f) }
            },
            label = "本文",
            focus = focus,
        ) {
            val templates = state.templates.orEmpty()
            if (templates.size > 1) {
                Templates(templates, state.template, onSelect = { onPerform(NewIssueAction.PickTemplate(it)) })
            }
            TitleField(title, Modifier.focusRequester(focus))
        }
    }
}

/** 文が変わるときだけ入れ替える。長い雛形は、初めから読めるようにする */
private fun TextFieldState.replaceWith(text: String) {
    if (this.text.contentEquals(text)) return
    edit {
        replace(0, length, text)
        placeCursorBeforeCharAt(0)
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
        EditorHeader(size, onClose, closeLabel = "閉じる") {
            if (state.canChangeRepository) {
                RepositoryButton(state, menuWidth = width - 12.dp, onPerform, Modifier.weight(1f))
            } else {
                // リポジトリの名前は、画面の上に見えている
                Text("新しい Issue", style = OctavoTheme.type.label, modifier = Modifier.weight(1f))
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
                    .clickable(onClickLabel = "リポジトリを選ぶ", role = Role.DropdownList) { isOpen = true }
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
            GlyphIcon(Glyph.Down, null, size = 12.dp, strokeWidth = 3f)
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
        ) { RepositoryRow(it.repository) }
    }
}

@Composable
private fun RowScope.RepositoryRow(repository: RepositoryRef) {
    val subtle = OctavoTheme.colors.subtle
    GlyphIcon(Glyph.Repository, null, size = 15.dp, tint = subtle, strokeWidth = 2.2f)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = subtle, fontWeight = FontWeight.Normal)) { append("${repository.owner}/") }
            append(repository.name)
        },
        style = OctavoTheme.type.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
}

/** 雛形の一覧。選ぶと、本文を雛形に入れ替える */
@Composable
private fun Templates(
    templates: List<IssueTemplate>,
    selected: IssueTemplate,
    onSelect: (IssueTemplate) -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier =
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(end = 10.dp, bottom = 8.dp)
                .selectableGroup(),
    ) {
        templates.forEach { template ->
            val isSelected = template.name == selected.name
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) colors.text else Color.Transparent)
                        .border(1.dp, if (isSelected) Color.Transparent else colors.subtle, CircleShape)
                        .selectable(isSelected, role = Role.RadioButton) { onSelect(template) }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 13.dp),
            ) {
                Text(
                    template.name.ifEmpty { "白紙" },
                    style = OctavoTheme.type.label,
                    color = if (isSelected) colors.background else colors.text,
                )
            }
        }
    }
}

private const val REPOSITORY = "リポジトリ"
