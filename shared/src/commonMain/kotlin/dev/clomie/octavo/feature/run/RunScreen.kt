package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.ApproveBar
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.checks.CausePlace
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.KnownTitle
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.notes.HandBar
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.time.rememberNow
import kotlin.time.Clock
import kotlin.time.Instant

/** 実行の画面から移る先 */
sealed interface RunPage {
    data class JobLog(
        val ref: JobRef,
    ) : RunPage

    data class Pull(
        val ref: PullRequestRef,
    ) : RunPage

    data class Commit(
        val repository: RepositoryRef,
        val sha: String,
    ) : RunPage

    data class Diff(
        val pull: PullRequestRef,
        val position: DiffPosition,
    ) : RunPage

    /** リポジトリのファイル */
    data class File(
        val place: CodePlace,
        val lines: LineRange?,
    ) : RunPage

    /** アプリに画面が無いもの */
    data class Web(
        val url: String,
    ) : RunPage
}

@Composable
fun RunRoute(
    viewModel: RunViewModel,
    onBack: () -> Unit,
    onOpen: (RunPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshEffects(onShow = { viewModel.refresh(byUser = false) }, whileVisible = { viewModel.keepRefreshing() })
    RunScreen(
        state,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpen,
        onShare,
        onCopy,
        modifier,
    )
}

/** ワークフローの 1 回の実行。ジョブを並べ、失敗したジョブの下に原因を見せる */
@Composable
fun RunScreen(
    state: RunUiState,
    onPerform: (RunAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpen: (RunPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System,
) {
    val run = state.run
    val now by rememberNow(clock, isTicking = run?.state?.isActive == true)
    // 計画と実行は、読み直すまで変わらない。1 秒ごとの時刻の更新では、図を作り直さない
    val graph = remember(run, state.plan) { run?.let { state.plan?.toGraph(it) } }
    val openLog = { job: Job -> onOpen(RunPage.JobLog(job.ref)) }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        RunHeader(state, onPerform, onBack, onOpen, onShare)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(
            state.progress.isLoading && !state.showsOnlyTitle,
            onRefresh,
            Modifier.weight(1f),
        ) {
            if (run == null) {
                KnownTitle(state.title, state.progress.isLoading)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "heading") { RunHeading(run, state.pull, showsFacts = !state.awaitsRows, now, onOpen) }
                    if (state.awaitsRows) {
                        item(key = "loading") { LoadingRow() }
                        return@LazyColumn
                    }
                    if (graph != null) {
                        item(key = "jobs") { JobsHeading(graph, run, state.showsGraph, now, openLog, onPerform) }
                    }
                    val showsGraph = graph != null && state.showsGraph
                    if (showsGraph) item(key = "graph") { JobGraphItem(graph, now, openLog) }
                    // 図の行には原因を続けられないため、失敗したジョブだけを図の下に並べる
                    items(if (showsGraph) run.failed else run.jobs, key = { "job:${it.ref.id}" }) {
                        ListedJob(state, run, it, now, onPerform, onOpen)
                    }
                    if (state.notices.isNotEmpty()) {
                        item(key = "notices") { ListHeading("Annotations", state.notices.size) }
                        items(state.notices, key = { "notice:${it.message}" }) { NoticeItem(it) }
                    }
                    artifacts(state, now, onPerform)
                }
            }
        }
        if (state.canApprove) {
            ApproveBar(enabled = !state.progress.isChanging, onApprove = { onPerform(RunAction.Approve) })
        }
        if (state.gates.isNotEmpty()) {
            // 承認した後に別の environment が待ち始めたら、書いたコメントを消す
            key(state.gates.map { it.environmentId }) {
                GatePanel(state.gates, now, canSend = !state.progress.isChanging, onReview = onPerform)
            }
        }
        if (run?.failed?.isNotEmpty() == true) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            HandBar(state.handoff, optional = Handoff.Part.Notes, onHand = { onCopy(it.toMessage()) })
        }
    }
}

private fun LazyListScope.artifacts(
    state: RunUiState,
    now: Instant,
    onPerform: (RunAction) -> Unit,
) {
    if (state.artifacts.isEmpty()) return
    item(key = "artifacts") { ListHeading("Artifacts", state.artifacts.size) }
    items(state.artifacts, key = { "artifact:${it.id}" }) { artifact ->
        val file = artifact.toFile(state.ref.repository)
        ArtifactItem(
            artifact,
            state.downloads[file.key],
            now,
            onDownload = { onPerform(RunAction.Download(file)) },
            onCancel = { onPerform(RunAction.CancelDownload(file)) },
        )
    }
}

/** 一覧のジョブ 1 つ。失敗したジョブには、原因を続ける */
@Composable
private fun ListedJob(
    state: RunUiState,
    run: Run,
    job: Job,
    now: Instant,
    onPerform: (RunAction) -> Unit,
    onOpen: (RunPage) -> Unit,
) {
    val waits =
        state.gates
            .takeIf { job.state == RunState.Waiting }
            ?.singleOrNull()
            ?.environment
    JobItem(run, job, now, onOpen = { onOpen(RunPage.JobLog(job.ref)) }, waitsFor = waits) {
        if (job.state == RunState.Failed) FailedJobDetail(state, job, onPerform, onOpen)
    }
}

/** ジョブの数と、一覧と流れ図を切り替えるボタン */
@Composable
private fun JobsHeading(
    graph: JobGraph,
    run: Run,
    showsGraph: Boolean,
    now: Instant,
    onOpen: (Job) -> Unit,
    onPerform: (RunAction) -> Unit,
) {
    val tint = OctavoTheme.colors.subtle
    var isFullScreen by rememberSaveable { mutableStateOf(false) }
    // 図には、GitHub がまだ作っていないジョブも並ぶ
    ListHeading("Jobs", if (showsGraph) graph.boxes.sumOf { it.rows.size } else run.jobs.size) {
        if (showsGraph) {
            GlyphButton(
                Glyph.Expand,
                "Full screen",
                { isFullScreen = true },
                size = 36.dp,
                glyphSize = 16.dp,
                tint = tint,
            )
        }
        val (glyph, description) = if (showsGraph) Glyph.Bullets to "View as list" else Glyph.Flow to "View as graph"
        GlyphButton(
            glyph,
            description,
            { onPerform(RunAction.ShowGraph(!showsGraph)) },
            size = 36.dp,
            glyphSize = 16.dp,
            tint = tint,
        )
    }
    if (isFullScreen) {
        val open = { job: Job ->
            isFullScreen = false
            onOpen(job)
        }
        JobGraphDialog(graph, now, open, onClose = { isFullScreen = false })
    }
}

/**
 * 失敗の場所を開く先。実行したコードと行が合う差分が無ければ、そのコミットのファイルを開く。
 *
 * 実行した後に push があると、今の差分とは行がずれる。
 */
internal fun RunUiState.pageOf(place: CausePlace): RunPage? {
    val run = run ?: return null
    if (place.position != null && pull?.isLatest == true) return RunPage.Diff(pull.ref, place.position)
    return RunPage.File(CodePlace(run.ref.repository, run.sha, place.path), place.line?.let { LineRange(it) })
}
