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

/** 選んだ行へのコメントを書く。範囲は、1 行ずつ動かして合わせられる */
@Composable
internal fun NoteEditor(
    anchor: NoteAnchor,
    draft: TextFieldState,
    onPerform: (NoteAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = { onPerform(NoteAction.ClearSelection) },
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.raised, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = 12.dp, top = 4.dp, end = 10.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (anchor.start == anchor.end) "${anchor.start}" else "${anchor.start}–${anchor.end}",
                style = OctavoTheme.type.label,
                modifier = Modifier.weight(1f),
            )
            EdgeButtons("始", "始まり") { onPerform(NoteAction.MoveSelection(SelectionEdge.First, it)) }
            EdgeButtons("終", "終わり") { onPerform(NoteAction.MoveSelection(SelectionEdge.Last, it)) }
        }
        NoteField(draft)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            GlyphButton(
                Glyph.Close,
                "やめる",
                onClick = {
                    draft.clearText()
                    onPerform(NoteAction.ClearSelection)
                },
                glyphSize = 17.dp,
            )
            PillButton(
                onClick = {
                    onPerform(NoteAction.Add(draft.text.toString()))
                    draft.clearText()
                },
                enabled = draft.text.isNotBlank(),
                color = colors.mark,
                contentColor = colors.onMark,
                minHeight = 38.dp,
            ) { Text("追加", fontSize = 13.sp) }
        }
    }
}

@Composable
private fun NoteField(draft: TextFieldState) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = draft,
        textStyle = OctavoTheme.type.body.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 6),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "コメント" },
        decorator = { field ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, FieldShape)
                    .border(1.dp, colors.line, FieldShape)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                if (draft.text.isEmpty()) {
                    Text("コメント", style = OctavoTheme.type.body, color = colors.subtle)
                }
                field()
            }
        },
    )
}

@Composable
private fun EdgeButtons(
    label: String,
    name: String,
    onMove: (Int) -> Unit,
) {
    Text(label, style = OctavoTheme.type.body.copy(fontSize = 12.sp), color = OctavoTheme.colors.subtle)
    GlyphButton(Glyph.Up, "${name}を 1 行上へ", { onMove(-1) }, strokeWidth = 2.4f)
    GlyphButton(Glyph.Down, "${name}を 1 行下へ", { onMove(1) }, strokeWidth = 2.4f)
}

private val FieldShape = RoundedCornerShape(9.dp)
