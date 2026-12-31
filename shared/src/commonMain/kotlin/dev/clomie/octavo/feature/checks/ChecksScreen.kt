package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.ApproveBar
import dev.clomie.octavo.core.actions.RerunButton
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.Checks
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.NoteText
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TimeButton
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.notes.HandBar
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.text.takeWhole
import dev.clomie.octavo.core.time.LocalDatePattern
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
            StatusBand(checks.failed.size, checks.cancelled.size, checks.running.size, checks.passed.size)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            if (checks != null) {
                CheckList(state, checks, now, initialOpen, onPerform, onOpenDiff, onOpenLog)
            }
        }
        if (state.held.canApprove && state.held.runs.isNotEmpty()) {
            ApproveBar(enabled = !state.progress.isChanging, onApprove = { onPerform(ChecksAction.Approve) })
        }
        if (checks?.unsuccessful?.isNotEmpty() == true) {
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
            (all.failed + all.running + all.cancelled + all.passed).mapNotNull { it.startedAt }.minOrNull()
        }
    val note =
        listOfNotNull(
            (state.subject as? ChecksSubject.Pull)?.let { "#${it.ref.number}" },
            checks?.sha?.takeWhole(SHA_LENGTH),
        ).joinToString(" · ")
    NamedBar(
        "Checks",
        onBack,
        note = {
            if (note.isNotEmpty()) NoteText(note)
            startedAt?.let { TimeButton(it, it.toAgoText(now, LocalDatePattern.current)) }
        },
    ) {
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
        items(state.held.runs, key = { "held:${it.id}" }) {
            HeldHeader(it)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        checks.byWorkflow().forEach { workflow ->
            val key = workflow.name ?: OTHERS
            item(key = "workflow:$key") {
                WorkflowHeader(workflow, key in open, onToggle = { toggle(key) })
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            items(workflow.unsuccessful, key = { "unsuccessful:${it.id}" }) { check ->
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
                RunningItem(check, state.previousDurationOf(check), now, onOpenLog)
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
        if (checks.isEmpty && state.held.runs.isEmpty()) item(key = "empty") { EmptyNotice(Glyph.Passed, "No checks") }
    }
}

private fun LazyListScope.finished(
    checks: List<Check>,
    now: Instant,
    showsAge: Boolean,
    onOpenLog: (Check) -> Unit,
) {
    items(checks, key = { "finished:${it.id}" }) {
        FinishedItem(it, now, showsAge, onOpenLog)
    }
    item { HorizontalDivider(color = OctavoTheme.colors.line) }
}

private val Checks.isEmpty: Boolean
    get() = listOf(failed, running, passed, skipped, cancelled, superseded).all { it.isEmpty() }

private const val SHA_LENGTH = 7

/** GitHub Actions ではないチェックのまとまり */
private const val OTHERS = ""

/** 古い結果のまとまり。ワークフローの名前には改行が入らないため、重ならない */
internal const val SUPERSEDED = "\n"
