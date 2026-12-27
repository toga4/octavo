package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.insertAtCursor
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.code.sourceText
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.editor.EditorField
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorPanel
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.FormatBar
import dev.clomie.octavo.core.mention.ListPlace
import dev.clomie.octavo.core.mention.MentionBox
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.text.takeWhole

/** 選んだ行 ([path] の [anchor]) へのコメントを書く */
@Composable
internal fun NoteEditor(
    path: String,
    anchor: NoteAnchor,
    draft: TextFieldState,
    size: EditorSize,
    isSaving: Boolean,
    /** GitHub に送るコメントの、メンションの候補。コピーするコメントでは null */
    people: List<Person>?,
    textSelection: SelectionState,
    codeStyle: TextStyle,
    onPerform: (NoteAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val selectedCode by remember(textSelection) { derivedStateOf { textSelection.sourceText } }
    val addButton = @Composable {
        AddButton(
            onClick = { onPerform(NoteAction.Add(draft.text.toString())) },
            enabled = draft.text.isNotBlank() && !isSaving,
        )
    }
    EditorPanel(
        size,
        onBack = { onPerform(NoteAction.ClearSelection) },
        top = {
            EditorHeader(
                title = if (size.isExpanded) placeText(path, anchor.range) else anchor.range,
                size = size,
                onClose = {
                    draft.clearText()
                    onPerform(NoteAction.ClearSelection)
                },
                action =
                    if (selectedCode.isBlank()) {
                        null
                    } else {
                        {
                            InsertCodeButton(selectedCode) {
                                // 選んだ文字は、選択を解除する前に読む。焦点を戻すと、選択を持つ一覧が焦点を失い、選択を解除する
                                draft.insertAtCursor(selectedCode)
                                textSelection.clear()
                                field.requestFocus()
                                keyboard?.show()
                            }
                        }
                    },
            )
            if (size.isExpanded) SelectedCode(path, anchor, codeStyle)
        },
        field = {
            if (people == null) {
                EditorField(draft, field, size, button = addButton)
            } else {
                MentionBox(
                    draft,
                    people,
                    if (size.isExpanded) ListPlace.Inside else ListPlace.Above,
                    onFind = { onPerform(NoteAction.FindPeople(it)) },
                ) { EditorField(draft, field, size) }
            }
        },
        modifier = modifier,
        bar = { if (people != null) FormatBar(draft, Modifier.padding(top = 2.dp), addButton) },
    )
}

@Composable
private fun AddButton(
    onClick: () -> Unit,
    enabled: Boolean,
) {
    val colors = OctavoTheme.colors
    PillButton(onClick, enabled = enabled, color = colors.mark, contentColor = colors.onMark, minHeight = 30.dp) {
        Text("Add", style = OctavoTheme.type.label)
    }
}

/** 選んだ行のコード。欄を広げて差分が見えない間も、何について書いているかを見せる */
@Composable
private fun SelectedCode(
    path: String,
    anchor: NoteAnchor,
    style: TextStyle,
) {
    Box(
        Modifier
            .padding(end = 10.dp, bottom = 8.dp)
            .clip(CodeShape)
            .background(OctavoTheme.colors.mark)
            .padding(start = 3.dp)
            .heightIn(max = 120.dp)
            .verticalScroll(rememberScrollState()),
    ) { CodeSnippet(path, anchor.code, anchor.side, style) }
}

/** 選んだ文字を入力欄へ入れるボタン。長い文字は、1 行目の先頭だけを見せる */
@Composable
private fun InsertCodeButton(
    code: String,
    onClick: () -> Unit,
) {
    val color = OctavoTheme.colors.accent
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .border(1.dp, color, CircleShape)
                // 押したときに焦点を取ると、選択を持つ一覧が焦点を失い、押す前に選択が解除される
                .focusProperties { canFocus = false }
                .clickable(onClickLabel = "Insert the selected text", role = Role.Button, onClick = onClick)
                .heightIn(min = 28.dp)
                .padding(start = 9.dp, end = 11.dp),
    ) {
        GlyphIcon(Glyph.ArrowDown, null, size = 13.dp, tint = color, strokeWidth = 2.4f)
        Text(
            code.preview(),
            style = OctavoTheme.type.metaCode.copy(fontSize = 12.sp),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 1 行目の字下げを除いた先頭の [PREVIEW_LENGTH] 文字。続きがあれば「…」を付ける */
private fun String.preview(): String {
    val first = lineSequence().first().trim()
    val shown = first.takeWhole(PREVIEW_LENGTH)
    return if (shown.length < first.length || '\n' in this) "$shown…" else shown
}

private const val PREVIEW_LENGTH = 24

private val CodeShape = RoundedCornerShape(9.dp)
