package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.editorHeight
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
    textSelection: SelectionState,
    codeStyle: TextStyle,
    onPerform: (NoteAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val selectedCode by remember(textSelection) { derivedStateOf { textSelection.sourceText } }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { if (size.isExpanded) size.toggle() else onPerform(NoteAction.ClearSelection) },
    )
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.raised, if (size.isExpanded) RectangleShape else PanelShape)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = 12.dp, bottom = 12.dp),
    ) {
        EditorHeader(
            title = if (size.isExpanded) "${path.substringAfterLast('/')} ${anchor.range}" else anchor.range,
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
        if (size.isExpanded) SelectedCode(anchor, codeStyle)
        NoteField(
            draft,
            field,
            size,
            canAdd = draft.text.isNotBlank() && !isSaving,
            onAdd = { onPerform(NoteAction.Add(draft.text.toString())) },
            Modifier.padding(end = 10.dp),
        )
    }
}

/** 選んだ行のコード。欄を広げて差分が見えない間も、何について書いているかを見せる */
@Composable
private fun SelectedCode(
    anchor: NoteAnchor,
    style: TextStyle,
) {
    Box(
        Modifier
            .padding(end = 10.dp, bottom = 8.dp)
            .clip(FieldShape)
            .background(OctavoTheme.colors.mark)
            .padding(start = 3.dp)
            .heightIn(max = 120.dp)
            .verticalScroll(rememberScrollState()),
    ) { CodeSnippet(anchor.code, anchor.side, style) }
}

/** 入力欄。「追加」は欄の右下に置き、長い文でも文字が隠れないように、文字の下の行に並べる */
@Composable
private fun NoteField(
    draft: TextFieldState,
    focus: FocusRequester,
    size: EditorSize,
    canAdd: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = draft,
        textStyle = OctavoTheme.type.body.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2),
        modifier =
            modifier
                .fillMaxWidth()
                .editorHeight(size)
                .focusRequester(focus)
                .semantics { contentDescription = "コメント" },
        decorator = { field ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, FieldShape)
                    .border(1.dp, colors.line, FieldShape)
                    .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 6.dp),
            ) {
                Box(Modifier.weight(1f, fill = size.isFixed).padding(end = 4.dp)) {
                    if (draft.text.isEmpty()) {
                        Text("コメント", style = OctavoTheme.type.body, color = colors.subtle)
                    }
                    field()
                }
                PillButton(
                    onClick = onAdd,
                    enabled = canAdd,
                    color = colors.mark,
                    contentColor = colors.onMark,
                    minHeight = 30.dp,
                    modifier = Modifier.align(Alignment.End),
                ) { Text("追加", fontSize = 12.5.sp) }
            }
        },
    )
}

/** 選んだ文字を入力欄へ入れるボタン。長い文字は、1 行目の先頭だけを見せる */
@Composable
private fun InsertCodeButton(
    code: String,
    onClick: () -> Unit,
) {
    val color = OctavoTheme.colors.keyword
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .border(1.dp, color, CircleShape)
                // 押したときに焦点を取ると、選択を持つ一覧が焦点を失い、押す前に選択が解除される
                .focusProperties { canFocus = false }
                .clickable(onClickLabel = "選んだ文字を入力欄に入れる", role = Role.Button, onClick = onClick)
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

private val PanelShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
private val FieldShape = RoundedCornerShape(9.dp)
