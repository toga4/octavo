package dev.clomie.octavo.feature.file

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.code.lineText
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.TextBox
import dev.clomie.octavo.core.editor.CodeField
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorPanel
import dev.clomie.octavo.core.editor.EditorSize

/** 選んだ行を直し、コミットの文とブランチを決めて、コミットする */
@Composable
internal fun LineEditor(
    state: LineEditUiState,
    draft: EditDraft,
    size: EditorSize,
    codeStyle: TextStyle,
    onPerform: (LineEditAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = rememberTextFieldState(draft.text)
    val message = rememberTextFieldState(draft.message)
    val focus = remember { FocusRequester() }
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(text, message) {
        focus.requestFocus()
        snapshotFlow { "${text.text}" to "${message.text}" }.collect { (text, message) ->
            currentOnPerform(LineEditAction.Write(text, message))
        }
    }
    Column(modifier) {
        state.progress.error?.let { ErrorRow(it, onRetry = null) }
        EditorPanel(
            size,
            onBack = { onPerform(LineEditAction.Close) },
            top = {
                EditorHeader(
                    title = placeText(draft.place.path, lineText(draft.lines.first, draft.lines.last)),
                    size = size,
                    onClose = { onPerform(LineEditAction.Close) },
                    glyph = Glyph.Edit,
                )
            },
            field = { CodeField(text, focus, size, codeStyle) },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp, end = 10.dp),
            ) {
                TextBox(message, label = "Commit message", hint = draft.defaultMessage)
                CommitBar(state, draft.place.revision.orEmpty(), onPerform)
            }
        }
    }
}

/** コミットするブランチと、コミットのボタン */
@Composable
private fun CommitBar(
    state: LineEditUiState,
    branch: String,
    onPerform: (LineEditAction) -> Unit,
) = Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) {
        SegmentedChoice(
            listOf(Segment(false, branch, Glyph.Branch), Segment(true, "New branch", Glyph.Add)),
            state.isNewBranch,
            onSelect = { onPerform(LineEditAction.SetNewBranch(it)) },
        )
    }
    PillButton(onClick = { onPerform(LineEditAction.Commit) }, enabled = state.canCommit, minHeight = 34.dp) {
        GlyphIcon(Glyph.Check, "Commit changes", size = 17.dp, strokeWidth = 2.2f)
    }
}
