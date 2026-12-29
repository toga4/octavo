package dev.clomie.octavo.feature.branches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.BottomSheet
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TextBox
import dev.clomie.octavo.core.listing.PickField
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.task.Progress

/** 新しいブランチを作る画面。下から開く */
@Composable
internal fun NewBranchSheet(
    draft: NewBranch,
    progress: Progress,
    onPerform: (BranchesAction) -> Unit,
) = BottomSheet(onClose = { onPerform(NewBranchAction.Close) }) {
    val name = rememberTextFieldState()
    val written = name.text.trim().toString()
    Column(Modifier.padding(top = 4.dp, bottom = 14.dp)) {
        Row(Modifier.padding(start = ScreenEdge), verticalAlignment = Alignment.CenterVertically) {
            Text("New branch", Modifier.weight(1f), style = OctavoTheme.type.heading)
            GlyphButton(Glyph.Close, "Cancel", onClick = { onPerform(NewBranchAction.Close) })
        }
        // 作れなかったときは、ボタンをもう一度押す
        progress.error?.let { ErrorRow(it, onRetry = null) }
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = ScreenEdge, end = ScreenEdge, top = 4.dp, bottom = 12.dp),
        ) {
            TextBox(
                name,
                "Branch name",
                "Branch name",
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
            )
            PickField(
                NameChoice(draft.source),
                draft.sources,
                "Source",
                onFind = { onPerform(NewBranchAction.FindSources(it)) },
                onPick = { onPerform(NewBranchAction.PickSource(it.name)) },
            )
        }
        PillButton(
            onClick = { onPerform(NewBranchAction.Create(written)) },
            enabled = written.isNotEmpty() && !progress.isChanging,
            modifier = Modifier.padding(horizontal = ScreenEdge).fillMaxWidth(),
        ) {
            GlyphIcon(Glyph.Branch, null, size = 15.dp, strokeWidth = 2.4f)
            Text("Create branch")
        }
    }
}
