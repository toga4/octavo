package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.checks.CausePlace
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.notes.HandBar
import dev.clomie.octavo.core.notes.Handoff
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.time.rememberNow
import kotlin.time.Clock

/** 実行の画面から移る先 */
sealed interface RunPage {
    data class JobLog(
        val ref: JobRef,
    ) : RunPage

    data class Pull(
        val ref: PullRequestRef,
    ) : RunPage

    /** [pull] の中の 1 つのコミット */
    data class Commit(
        val pull: PullRequestRef,
        val sha: String,
    ) : RunPage

    data class Diff(
        val pull: PullRequestRef,
        val position: DiffPosition,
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
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System,
) {
    val run = state.run
    val now by rememberNow(clock, isTicking = run?.state?.isActive == true)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        RunHeader(state, onPerform, onBack, onOpen)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            if (run != null) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "heading") { RunHeading(run, state.pull, now, onOpen) }
                    items(run.jobs, key = { "job:${it.ref.id}" }) { job ->
                        val waits =
                            state.gates
                                .takeIf { job.state == RunState.Waiting }
                                ?.singleOrNull()
                                ?.environment
                        JobItem(run, job, now, onOpen = { onOpen(RunPage.JobLog(job.ref)) }, waitsFor = waits) {
                            if (job.state == RunState.Failed) FailureDetail(state, job, onPerform, onOpen)
                        }
                    }
                    if (state.notices.isNotEmpty()) {
                        item(key = "notices") { ListHeading("注意", state.notices.size) }
                        items(state.notices, key = { "notice:${it.message}" }) { NoticeItem(it) }
                    }
                    if (state.artifacts.isNotEmpty()) {
                        item(key = "artifacts") { ListHeading("成果物", state.artifacts.size) }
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
                }
            }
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

/** 失敗の場所を開く先。実行したコードと行が合う差分が無ければ、GitHub でそのコミットのファイルを開く */
internal fun RunUiState.pageOf(place: CausePlace): RunPage? {
    val run = run ?: return null
    if (place.position != null && pull?.isLatest == true) return RunPage.Diff(pull.ref, place.position)
    val line = place.line?.let { "#L$it" }.orEmpty()
    return RunPage.Web("https://github.com/${run.ref.repository}/blob/${run.sha}/${place.path}$line")
}
