package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.notes.NoteAnchor

/** 選んだ行へのコメントを書く */
@Composable
internal fun NoteEditor(
    anchor: NoteAnchor,
    draft: TextFieldState,
    isSaving: Boolean,
    onPerform: (NoteAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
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
                modifier = Modifier.weight(1f),
            )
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
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "コメント" },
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

private val HEADER_HEIGHT = 38.dp
private val FieldShape = RoundedCornerShape(9.dp)
