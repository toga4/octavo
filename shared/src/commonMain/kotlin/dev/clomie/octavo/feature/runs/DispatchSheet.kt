package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.listing.ChoiceLabel
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** ワークフローを手動で実行する画面。下から開く。[file] は、初めに選ぶワークフローのファイルの名前 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DispatchSheet(
    state: DispatchUiState,
    file: String?,
    onPerform: (DispatchAction) -> Unit,
    onClose: () -> Unit,
) {
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(Unit) { currentOnPerform(DispatchAction.Open(file)) }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        containerColor = OctavoTheme.colors.raised,
        contentColor = OctavoTheme.colors.text,
        dragHandle = null,
    ) { DispatchPanel(state, onPerform, onClose) }
}

@Composable
private fun DispatchPanel(
    state: DispatchUiState,
    onPerform: (DispatchAction) -> Unit,
    onClose: () -> Unit,
) {
    val workflow = state.workflow
    Column(Modifier.padding(top = 4.dp, bottom = 14.dp)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (workflow != null) WorkflowButton(workflow, state.workflows.orEmpty(), onPerform)
            }
            GlyphButton(Glyph.Close, "やめる", onClose)
        }
        state.progress.error?.let { error ->
            // 始められなかったときは、実行のボタンをもう一度押す
            ErrorRow(
                error,
                onRetry = ({ onPerform(DispatchAction.Open(file = null)) }).takeIf { state.workflows == null },
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        ) {
            state.branch?.let { branch ->
                PickField(
                    NameChoice(branch),
                    state.branches,
                    "ブランチ",
                    onFind = { onPerform(DispatchAction.FindBranches(it)) },
                    onPick = { onPerform(DispatchAction.PickBranch(it.name)) },
                )
            }
            workflow?.inputs?.forEach { input ->
                // 欄の決まりが変わったら、入力の途中の文を捨てて作り直す
                key(workflow.file, input) { InputField(input, state, onPerform) }
            }
            if (workflow == null && state.progress.error == null) {
                Text(
                    if (state.isLoading) "読み込み中" else "手動で実行できるワークフローが無い",
                    style = OctavoTheme.type.body,
                    color = OctavoTheme.colors.subtle,
                )
            }
        }
        if (workflow != null) {
            PillButton(
                onClick = { onPerform(DispatchAction.Start) },
                enabled = state.canStart,
                modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
            ) {
                GlyphIcon(Glyph.Play, null, size = 15.dp, strokeWidth = 2.4f)
                Text("${state.branch} で実行", maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
        }
    }
}

/** 実行するワークフロー。押すと、選ぶ一覧を開く */
@Composable
private fun WorkflowButton(
    workflow: ManualWorkflow,
    workflows: List<ManualWorkflow>,
    onPerform: (DispatchAction) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    var word by remember { mutableStateOf("") }
    MeasuredBox { width ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .clickable(onClickLabel = "ワークフローを選ぶ", role = Role.DropdownList) { isOpen = true }
                    .heightIn(min = 40.dp)
                    .padding(end = 8.dp),
        ) {
            GlyphIcon(Glyph.Play, null, size = 15.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.2f)
            Text(
                workflow.name,
                style = OctavoTheme.type.heading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            GlyphIcon(Glyph.Down, null, size = 12.dp, strokeWidth = 3f)
        }
        PickMenu(
            isOpen,
            Pick(
                picked = listOf(workflow),
                choices = Choices(workflows.filter { it.matches(word) }, isSearching = false),
                onFind = { word = it },
                onPick = {
                    isOpen = false
                    onPerform(DispatchAction.PickWorkflow(it))
                },
            ),
            hint = "ワークフローの名前",
            width,
            onClose = { isOpen = false },
        ) { ChoiceLabel(it.name) }
    }
}
