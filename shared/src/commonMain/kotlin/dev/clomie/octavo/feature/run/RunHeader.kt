package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.actions.RerunButton
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.platform.SharedLink

/** 実行の番号と、何回目かの選択・取り消し・再実行 */
@Composable
internal fun RunHeader(
    state: RunUiState,
    onPerform: (RunAction) -> Unit,
    onBack: () -> Unit,
    onOpen: (RunPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val run = state.run
    Row(modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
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
                GlyphButton(Glyph.Stop, "Cancel run", onClick = { onPerform(RunAction.Cancel()) }, strokeWidth = 2.2f)
            }
            if (run.canRerun && !state.progress.isChanging) {
                RerunButton(
                    failed = run.failed.size,
                    all = run.jobs.size,
                    onRerunFailures = { onPerform(RunAction.RerunFailed(it)) },
                    onRerunAll = { onPerform(RunAction.RerunAll(it)) },
                )
            }
            MoreMenu(run, onPerform, onOpen)
        }
        val title = run?.let { "${it.workflow} #${it.number}" } ?: "${state.ref.repository}"
        ShareButton(SharedLink(state.ref.url, title), onShare)
    }
}

@Composable
private fun AttemptChip(
    run: Run,
    onPerform: (RunAction) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        MenuChip(
            "Attempt #${run.attempt}",
            "Choose an attempt",
            onClick = { isOpen = true },
            isChosen = run.attempt != run.lastAttempt,
        )
        ChoiceMenu(
            isOpen,
            (run.lastAttempt downTo 1).map { MenuChoice(it, "Attempt #$it", isCurrent = it == run.attempt) },
            onClose = { isOpen = false },
            onSelect = { onPerform(RunAction.ShowAttempt(it)) },
        )
    }
}

private enum class MoreItem(
    val label: String,
    val glyph: Glyph,
) {
    ForceCancel("Force cancel", Glyph.Stop),
    Source("Workflow file", Glyph.File),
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
        GlyphButton(Glyph.More, "More", onClick = { isOpen = true }, strokeWidth = 3f)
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
