package dev.clomie.octavo.feature.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.actions.elapsed
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.FoldMarkSize
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.time.rememberNow
import dev.clomie.octavo.core.time.toClockText
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun JobRoute(
    viewModel: JobViewModel,
    onBack: () -> Unit,
    onOpenRun: (RunRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshEffects(onShow = { viewModel.refresh(byUser = false) }, whileVisible = { viewModel.keepRefreshing() })
    val currentOnOpenRun by rememberUpdatedState(onOpenRun)
    LaunchedEffect(state.isRerun) {
        if (state.isRerun) {
            viewModel.perform(JobAction.RunOpened)
            currentOnOpenRun(state.ref.run)
        }
    }
    JobScreen(
        state,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpenRun = { onOpenRun(state.ref.run) },
        onOpenInBrowser = { onOpenInBrowser(state.ref.url) },
        onShare,
        modifier,
    )
}

/** 1 つのジョブ。ステップを並べ、開いたステップの下にログを続ける */
@Composable
fun JobScreen(
    state: JobUiState,
    onPerform: (JobAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenRun: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System,
) {
    val now by rememberNow(clock, isTicking = state.page?.job?.state == RunState.Running)
    val sections = remember(state.page, state.log, state.openSteps, state.openGroups) { sectionsOf(state) }
    val list = rememberLazyListState()
    val sideways = remember(state.lineDisplay) { if (state.lineDisplay == LineDisplay.Scroll) SidewaysLog() else null }
    ShowTarget(state.target, sections, list)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        if (state.search == null) {
            JobHeader(state, now, onPerform, onBack, onOpenRun, onShare = { onShare(state.shared) })
        } else {
            SearchBar(
                state.search.word,
                hint = "Search logs",
                onChange = { onPerform(JobAction.Search(it)) },
                onClose = { onPerform(JobAction.CloseSearch) },
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        Box(Modifier.weight(1f)) {
            RefreshBox(state.progress.isLoading, onRefresh) {
                // 長押しで選んだ文をコピーできる
                SelectionContainer {
                    LazyColumn(
                        state = list,
                        // 最後の行が、右下のボタンに隠れないようにする
                        contentPadding = PaddingValues(bottom = 72.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        for (section in sections) {
                            // ログを送っている間も、開いたステップを閉じられるように、見出しを上に残す
                            section.step?.let { step ->
                                stickyHeader(key = "step:${step.number}") {
                                    StepHeading(step, section.isOpen, now, onPerform)
                                }
                            }
                            itemsIndexed(section.rows, key = { _, row -> row.key }) { index, row ->
                                val top = if (index == 0) 5.dp else 0.dp
                                val bottom = if (index == section.rows.lastIndex) 7.dp else 0.dp
                                Box(Modifier.padding(top = top, bottom = bottom)) {
                                    LogRowView(row, state, sideways, onPerform, onOpenInBrowser)
                                }
                            }
                        }
                    }
                }
            }
            if (state.marks.isNotEmpty()) {
                MarkMover(state, onPerform, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 18.dp))
            }
        }
    }
}

/** 移り先の行を、画面の上から 3 分の 1 に見せる */
@Composable
private fun ShowTarget(
    target: LogTarget?,
    sections: List<StepSection>,
    list: LazyListState,
) {
    val currentSections by rememberUpdatedState(sections)
    LaunchedEffect(target) {
        val index = target?.let { currentSections.indexOf(it.position) } ?: return@LaunchedEffect
        // 画面を作り直した直後は、まだ高さが決まっていない。そのまま送ると、行がステップの見出しの裏に隠れる
        val height = snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        list.scrollToItem(index, -height / 3)
    }
}

@Composable
private fun LogRowView(
    row: LogRow,
    state: JobUiState,
    sideways: SidewaysLog?,
    onPerform: (JobAction) -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    when (row) {
        is LogRow.Notice -> {
            LogNotice(row.log, onOpenInBrowser)
        }

        is LogRow.Line -> {
            LogLineView(
                row,
                word = state.search?.word.orEmpty(),
                target = state.target.takeIf { state.marks.getOrNull(state.marked) == row.position },
                sideways = sideways,
                onToggle = { onPerform(JobAction.ToggleGroup(row.position)) },
            )
        }
    }
}

@Composable
private fun StepHeading(
    step: Step,
    isOpen: Boolean,
    now: Instant,
    onPerform: (JobAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    // 動いていないステップに、ログは無い
    val canOpen = step.state != RunState.Skipped && step.state != RunState.Queued
    val look = step.state.look(colors)
    Column(Modifier.background(if (isOpen) colors.surface else colors.background)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        enabled = canOpen,
                        onClickLabel = if (isOpen) "Collapse" else "View logs",
                        role = Role.Button,
                    ) { onPerform(JobAction.ToggleStep(step.number)) }
                    .heightIn(min = 36.dp)
                    .padding(horizontal = ScreenEdge),
        ) {
            GlyphIcon(look.glyph, look.label, size = 13.dp, tint = look.color, strokeWidth = 3f)
            Text(
                step.name,
                style =
                    OctavoTheme.type.body.copy(
                        fontWeight = if (isOpen) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                color = if (canOpen) colors.text else colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(step.timeText(now), style = OctavoTheme.type.meta, color = colors.subtle)
            if (canOpen) FoldMark(isOpen) else Spacer(Modifier.size(FoldMarkSize))
        }
        HorizontalDivider(color = colors.line)
    }
}

private fun Step.timeText(now: Instant) = elapsed(now)?.toClockText().orEmpty()

/** ログの代わりに見せる、読めない理由 */
@Composable
private fun LogNotice(
    log: LogState,
    onOpenInBrowser: () -> Unit,
) {
    val colors = OctavoTheme.colors
    if (log == LogState.Loading) {
        LoadingRow()
        HorizontalDivider(color = colors.line)
        return
    }
    val text =
        when (log) {
            LogState.Loading -> return
            LogState.Unfinished -> "Logs are available after the job finishes"
            LogState.Missing -> "The logs have expired"
            is LogState.Found -> if (log.log.isCut) "Only the end of this large log is shown" else "No logs"
        }
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 33.dp, end = 4.dp),
        ) {
            Text(text, style = OctavoTheme.type.body, color = colors.subtle, modifier = Modifier.weight(1f))
            GlyphButton(
                Glyph.External,
                "View logs in browser",
                onOpenInBrowser,
                glyphSize = 16.dp,
                tint = colors.subtle,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}

private val JobUiState.shared get() = SharedLink(ref.url, page?.job?.name ?: "${ref.run.repository}")
