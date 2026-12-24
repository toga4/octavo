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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.selection.SelectionState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.text.takeWhole

/** 選んだ行へのコメントを書く */
@Composable
internal fun NoteEditor(
    anchor: NoteAnchor,
    draft: TextFieldState,
    isSaving: Boolean,
    textSelection: SelectionState,
    onPerform: (NoteAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val selectedCode by remember(textSelection) { derivedStateOf { textSelection.sourceText } }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { onPerform(NoteAction.ClearSelection) },
    )
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.raised, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (anchor.start == anchor.end) "${anchor.start}" else "${anchor.start}–${anchor.end}",
                style = OctavoTheme.type.label,
                modifier = Modifier.padding(end = 8.dp),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (selectedCode.isNotBlank()) {
                    InsertCodeButton(selectedCode) {
                        // 選んだ文字は、選択を解除する前に読む。焦点を戻すと、選択を持つ一覧が焦点を失い、選択を解除する
                        draft.insertAtCursor(selectedCode)
                        textSelection.clear()
                        field.requestFocus()
                        keyboard?.show()
                    }
                }
            }
            GlyphButton(
                Glyph.Close,
                "やめる",
                onClick = {
                    draft.clearText()
                    onPerform(NoteAction.ClearSelection)
                },
                size = HEADER_HEIGHT,
                glyphSize = 17.dp,
            )
        }
        NoteField(
            draft,
            field,
            canAdd = draft.text.isNotBlank() && !isSaving,
            onAdd = { onPerform(NoteAction.Add(draft.text.toString())) },
            Modifier.padding(end = 10.dp),
        )
    }
}

/** 入力欄。「追加」は欄の右下に置き、長い文でも文字が隠れないように、文字の下の行に並べる */
@Composable
private fun NoteField(
    draft: TextFieldState,
    focus: FocusRequester,
    canAdd: Boolean,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = draft,
        textStyle = OctavoTheme.type.body.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 6),
        modifier = modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "コメント" },
        decorator = { field ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, FieldShape)
                    .border(1.dp, colors.line, FieldShape)
                    .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 6.dp),
            ) {
                Box(Modifier.padding(end = 4.dp)) {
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

private val HEADER_HEIGHT = 38.dp
private val FieldShape = RoundedCornerShape(9.dp)
