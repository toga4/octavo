package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.text.takeWhole
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ChecksRoute(
    viewModel: ChecksViewModel,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    // 実行中のチェックがある間の読み直しは、画面が見えている間だけ続ける
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepRefreshing() }
    }
    ChecksScreen(
        state = state,
        onPerform = viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onOpenInBrowser = onOpenInBrowser,
        onCopy = onCopy,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChecksScreen(
    state: ChecksUiState,
    onPerform: (ChecksAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialOpen: Set<CheckGroup> = emptySet(),
    clock: Clock = Clock.System,
) {
    val checks = state.checks
    val now by rememberNow(clock, isTicking = state.hasRunning)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Header(state, now, onPerform, onBack)
        if (checks != null && !checks.isEmpty) {
            StatusBand(checks.failed.size, checks.running.size, checks.passed.size)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        PullToRefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            if (checks != null) {
                CheckList(state, checks, now, initialOpen, onPerform, onOpenDiff, onOpenInBrowser)
            }
        }
        if (checks?.failed?.isNotEmpty() == true) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            HandButton(state, onCopy)
        }
    }
}

@Composable
private fun Header(
    state: ChecksUiState,
    now: Instant,
    onPerform: (ChecksAction) -> Unit,
    onBack: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val checks = state.checks
    val startedAt =
        checks?.let { all ->
            (all.failed + all.running + all.passed).mapNotNull { it.startedAt }.minOrNull()
        }
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Text("CI", style = OctavoTheme.type.heading)
        Text(
            listOfNotNull(
                "#${state.ref.number}",
                checks?.sha?.takeWhole(SHA_LENGTH),
                startedAt?.let { (now - it).toAgoText() },
            ).joinToString(" · "),
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            modifier = Modifier.padding(start = 6.dp).weight(1f),
        )
        val canRerun = checks?.rerunnableRuns?.isNotEmpty() == true && !state.progress.isChanging
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(40.dp)
                    .clickable(enabled = canRerun, role = Role.Button) { onPerform(ChecksAction.RerunFailed) },
        ) {
            GlyphIcon(Glyph.Reload, "失敗だけ再実行", tint = if (canRerun) colors.text else colors.line)
        }
    }
}

@Composable
private fun CheckList(
    state: ChecksUiState,
    checks: Checks,
    now: Instant,
    initialOpen: Set<CheckGroup>,
    onPerform: (ChecksAction) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initialOpen) }
    LazyColumn(state = rememberLazyListState(), modifier = Modifier.fillMaxSize()) {
        items(checks.failed, key = { "failed:${it.id}" }) { check ->
            FailedItem(
                check = check,
                cause = state.causes[check.id],
                isSelected = check.id in state.selected,
                canRerun = checks.canRerun(check) && !state.progress.isChanging,
                onPerform = onPerform,
                onOpenDiff = onOpenDiff,
                onOpenInBrowser = onOpenInBrowser,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        items(checks.running, key = { "running:${it.id}" }) { check ->
            RunningItem(check, state.previousDurationOf(check), now)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        groups(checks, now, open) { group -> open = if (group in open) open - group else open + group }
        if (checks.isEmpty) item(key = "empty") { NoChecks() }
    }
}

private val Checks.isEmpty: Boolean
    get() = failed.isEmpty() && running.isEmpty() && passed.isEmpty() && skipped.isEmpty() && superseded.isEmpty()

/** 折りたたんだまとまり */
enum class CheckGroup(
    val label: String,
) {
    Passed("成功"),
    Skipped("スキップ"),
    Superseded("古い結果"),
}

private fun Checks.of(group: CheckGroup) =
    when (group) {
        CheckGroup.Passed -> passed
        CheckGroup.Skipped -> skipped
        CheckGroup.Superseded -> superseded
    }

private fun LazyListScope.groups(
    checks: Checks,
    now: Instant,
    open: Set<CheckGroup>,
    onToggle: (CheckGroup) -> Unit,
) {
    CheckGroup.entries.filter { checks.of(it).isNotEmpty() }.forEach { group ->
        val items = checks.of(group)
        item(key = "group:$group") {
            Column {
                GroupHeader(group.label, items.size, group in open, onToggle = { onToggle(group) })
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
        }
        if (group in open) {
            items(items, key = { "${group.name}:${it.id}" }) {
                FinishedItem(it, now, showsAge = group == CheckGroup.Superseded)
            }
        }
    }
}

@Composable
private fun NoChecks() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
    ) {
        GlyphIcon(Glyph.Passed, null, size = 28.dp, tint = OctavoTheme.colors.line)
        Text("チェックなし", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    }
}

/** 選んだ失敗を、Claude に貼る文にしてコピーする */
@Composable
private fun HandButton(
    state: ChecksUiState,
    onCopy: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = state.selected.size
    // 選び直したら、コピーした印を消す
    var isCopied by rememberSaveable(state.selected) { mutableStateOf(false) }
    PillButton(
        onClick = {
            onCopy(state.failuresToHand.toMessage())
            isCopied = true
        },
        enabled = count > 0,
        color = colors.mark,
        contentColor = colors.onMark,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (isCopied) GlyphIcon(Glyph.Check, "コピーした", size = 17.dp, strokeWidth = 2.2f)
        Text(if (count > 0) "Claude $count" else "Claude", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
    }
}

private const val SHA_LENGTH = 7
