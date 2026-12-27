package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.RerunButton
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.Checks
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.notes.HandBar
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.text.takeWhole
import dev.clomie.octavo.core.time.rememberNow
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ChecksRoute(
    viewModel: ChecksViewModel,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenJob: (JobRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshEffects(onShow = { viewModel.refresh(byUser = false) }, whileVisible = { viewModel.keepRefreshing() })
    ChecksScreen(
        state = state,
        onPerform = viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onOpenLog = { check ->
            val source = check.source
            if (source is CheckSource.ActionsJob) {
                onOpenJob(source.refIn(state.subject.repository))
            } else {
                check.url?.let(onOpenInBrowser)
            }
        },
        onCopy = onCopy,
        modifier = modifier,
    )
}

@Composable
fun ChecksScreen(
    state: ChecksUiState,
    onPerform: (ChecksAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenLog: (Check) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 初めから開いておくワークフロー */
    initialOpen: Set<String> = emptySet(),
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
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            if (checks != null) {
                CheckList(state, checks, now, initialOpen, onPerform, onOpenDiff, onOpenLog)
            }
        }
        if (checks?.failed?.isNotEmpty() == true) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            HandBar(
                state.handoff,
                optional = Handoff.Part.Notes,
                onHand = {
                    onCopy(it.toMessage())
                    onPerform(ChecksAction.Hand(it.noteIds))
                },
            )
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
    val checks = state.checks
    val startedAt =
        checks?.let { all ->
            (all.failed + all.running + all.passed).mapNotNull { it.startedAt }.minOrNull()
        }
    val note =
        listOfNotNull(
            (state.subject as? ChecksSubject.Pull)?.let { "#${it.ref.number}" },
            checks?.sha?.takeWhole(SHA_LENGTH),
            startedAt?.let { (now - it).toAgoText() },
        ).joinToString(" · ")
    NamedBar("Checks", onBack, note = note) {
        RerunButton(
            failed = checks?.rerunnableFailures.orEmpty().size,
            all = checks?.rerunnable.orEmpty().size,
            onRerunFailures = { onPerform(ChecksAction.RerunFailed(it)) },
            onRerunAll = { onPerform(ChecksAction.RerunAll(it)) },
            enabled = checks?.rerunnable?.isNotEmpty() == true && !state.progress.isChanging,
        )
    }
}

@Composable
private fun CheckList(
    state: ChecksUiState,
    checks: Checks,
    now: Instant,
    initialOpen: Set<String>,
    onPerform: (ChecksAction) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenLog: (Check) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(initialOpen) }
    val toggle = { key: String -> open = if (key in open) open - key else open + key }
    LazyColumn(state = rememberLazyListState(), modifier = Modifier.fillMaxSize()) {
        checks.byWorkflow().forEach { workflow ->
            val key = workflow.name ?: OTHERS
            item(key = "workflow:$key") {
                WorkflowHeader(workflow, key in open, onToggle = { toggle(key) })
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            items(workflow.failed, key = { "failed:${it.id}" }) { check ->
                FailedItem(
                    check = check,
                    cause = state.causes[check.id],
                    isSelected = check.id in state.selected,
                    canRerun = checks.canRerun(check) && !state.progress.isChanging,
                    onPerform = onPerform,
                    onOpenDiff = onOpenDiff,
                    onOpenLog = onOpenLog,
                )
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            items(workflow.running, key = { "running:${it.id}" }) { check ->
                RunningItem(check, state.previousDurationOf(check), now, Modifier.opensLog(check, onOpenLog))
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            if (key in open) finished(workflow.finished, now, showsAge = false, onOpenLog)
        }
        if (checks.superseded.isNotEmpty()) {
            item(key = "superseded") {
                SupersededHeader(checks.superseded.size, SUPERSEDED in open, onToggle = { toggle(SUPERSEDED) })
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            if (SUPERSEDED in open) finished(checks.superseded, now, showsAge = true, onOpenLog)
        }
        if (checks.isEmpty) item(key = "empty") { NoChecks() }
    }
}

private fun LazyListScope.finished(
    checks: List<Check>,
    now: Instant,
    showsAge: Boolean,
    onOpenLog: (Check) -> Unit,
) {
    items(checks, key = { "finished:${it.id}" }) {
        FinishedItem(it, now, showsAge, Modifier.opensLog(it, onOpenLog))
    }
    item { HorizontalDivider(color = OctavoTheme.colors.line) }
}

private val Checks.isEmpty: Boolean
    get() = failed.isEmpty() && running.isEmpty() && passed.isEmpty() && skipped.isEmpty() && superseded.isEmpty()

/** 押すと、[check] のログを開く */
private fun Modifier.opensLog(
    check: Check,
    onOpenLog: (Check) -> Unit,
) = clickable(enabled = check.hasPage, onClickLabel = "View logs", role = Role.Button) { onOpenLog(check) }

@Composable
private fun NoChecks() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
    ) {
        GlyphIcon(Glyph.Passed, null, size = 28.dp, tint = OctavoTheme.colors.line)
        Text("No checks", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    }
}

private const val SHA_LENGTH = 7

/** GitHub Actions ではないチェックのまとまり */
private const val OTHERS = ""

/** 古い結果のまとまり。ワークフローの名前には改行が入らないため、重ならない */
internal const val SUPERSEDED = "\n"
