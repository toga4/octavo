package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 実行の番号と、何回目かの選択・取り消し・再実行 */
@Composable
internal fun RunHeader(
    state: RunUiState,
    onPerform: (RunAction) -> Unit,
    onBack: () -> Unit,
    onOpen: (RunPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val run = state.run
    Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            if (run != null) {
                Text(
                    "${run.workflow} #${run.number}",
                    style = OctavoTheme.type.body.copy(fontSize = 13.5.sp),
                    color = OctavoTheme.colors.subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (run.lastAttempt > 1) AttemptChip(run, onPerform)
            }
        }
        if (run != null) {
            if (run.state.isActive) {
                GlyphButton(Glyph.Stop, "取り消す", onClick = { onPerform(RunAction.Cancel()) }, strokeWidth = 2.2f)
            }
            if (run.canRerun && !state.progress.isChanging) RerunMenu(run, onPerform)
            MoreMenu(run, onPerform, onOpen)
        }
        GlyphButton(
            Glyph.External,
            "ブラウザで開く",
            onClick = { onOpen(RunPage.Web(state.ref.url)) },
            glyphSize = 17.dp,
        )
    }
}

@Composable
private fun AttemptChip(
    run: Run,
    onPerform: (RunAction) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        MenuChip("${run.attempt} 回目", "何回目の実行かを選ぶ", onClick = { isOpen = true })
        ChoiceMenu(
            isOpen,
            (run.lastAttempt downTo 1).map { MenuChoice(it, "$it 回目", isCurrent = it == run.attempt) },
            onClose = { isOpen = false },
            onSelect = { onPerform(RunAction.ShowAttempt(it)) },
        )
    }
}

/** 失敗したジョブだけか、すべてのジョブを動かし直す */
@Composable
private fun RerunMenu(
    run: Run,
    onPerform: (RunAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    var withDebugLog by remember { mutableStateOf(false) }

    fun rerun(action: RunAction) {
        isOpen = false
        onPerform(action)
    }
    Box {
        GlyphButton(Glyph.Reload, "再実行", onClick = { isOpen = true })
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colors.raised,
        ) {
            if (run.failed.isNotEmpty()) {
                RerunChoice(Glyph.Close, colors.removed, "失敗したジョブだけ", run.failed.size) {
                    rerun(RunAction.RerunFailed(withDebugLog))
                }
            }
            RerunChoice(Glyph.Reload, colors.text, "すべてのジョブ", run.jobs.size) {
                rerun(RunAction.RerunAll(withDebugLog))
            }
            HorizontalDivider(color = colors.line)
            DropdownMenuItem(
                modifier =
                    Modifier.height(40.dp).semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(withDebugLog)
                    },
                text = { Text("デバッグのログを付ける", style = OctavoTheme.type.body) },
                leadingIcon = { GlyphIcon(Glyph.Log, null, tint = colors.subtle) },
                trailingIcon = { CheckMark(withDebugLog, tickColor = colors.raised) },
                onClick = { withDebugLog = !withDebugLog },
            )
        }
    }
}

@Composable
private fun RerunChoice(
    glyph: Glyph,
    tint: Color,
    label: String,
    count: Int,
    onClick: () -> Unit,
) = DropdownMenuItem(
    modifier = Modifier.height(40.dp),
    text = { Text(label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
    leadingIcon = { GlyphIcon(glyph, null, tint = tint, strokeWidth = 2.6f) },
    trailingIcon = { Text("$count", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle) },
    onClick = onClick,
)

private enum class MoreItem(
    val label: String,
    val glyph: Glyph,
) {
    ForceCancel("待たずに取り消す", Glyph.Stop),
    Source("ワークフローのファイル", Glyph.File),
}

@Composable
private fun MoreMenu(
    run: Run,
    onPerform: (RunAction) -> Unit,
    onOpen: (RunPage) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val items = MoreItem.entries.filter { it != MoreItem.ForceCancel || run.state.isActive }
    Box {
        GlyphButton(Glyph.More, "そのほか", onClick = { isOpen = true }, strokeWidth = 3f)
        ChoiceMenu(
            isOpen,
            items.map { MenuChoice(it, it.label) { GlyphIcon(it.glyph, null) } },
            onClose = { isOpen = false },
            onSelect = {
                when (it) {
                    MoreItem.ForceCancel -> onPerform(RunAction.Cancel(isForced = true))
                    MoreItem.Source -> onOpen(RunPage.Web("${run.ref.url}/workflow"))
                }
            },
        )
    }
}
