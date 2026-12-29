package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.actions.RerunButton
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.PlaceText
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TopBar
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
    val number = run?.let { "${it.workflow} #${it.number}" }
    TopBar(
        onBack,
        modifier,
        buttons = {
            if (run != null) {
                RunButtons(state, run, onPerform)
                MoreMenu(moreItems(run, onPerform, onOpen))
            }
            ShareButton(SharedLink(state.ref.url, number ?: "${state.ref.repository}"), onShare)
        },
    ) {
        if (number != null) PlaceText(number, Modifier.weight(1f, fill = false))
        if (run != null && run.lastAttempt > 1) AttemptChip(run, onPerform)
    }
}

/** 実行の取り消しと再実行 */
@Composable
private fun RunButtons(
    state: RunUiState,
    run: Run,
    onPerform: (RunAction) -> Unit,
) {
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

private fun moreItems(
    run: Run,
    onPerform: (RunAction) -> Unit,
    onOpen: (RunPage) -> Unit,
) = listOfNotNull(
    MoreItem("Force cancel", Glyph.Stop) { onPerform(RunAction.Cancel(isForced = true)) }.takeIf { run.state.isActive },
    MoreItem("Workflow file", Glyph.File) {
        onOpen(run.file?.let { RunPage.File(it, lines = null) } ?: RunPage.Web("${run.ref.url}/workflow"))
    },
)
