package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.talk.TalkViewModel

/**
 * PR の差分。すべての変更か、一部のコミットの変更を見せる。
 *
 * 一部のコミットの差分は、行番号が PR 全体の差分と違うため、見るだけにする。
 */
@Composable
fun DiffRoute(
    pull: PullRequestRef,
    commitsViewModel: CommitsViewModel,
    talkViewModel: TalkViewModel,
    /** 対象ごとに別の ViewModel を渡す。範囲を変えて戻したときに、読んでいた位置と付けた印を残すためである */
    viewModelOf: @Composable (DiffSubject) -> DiffViewModel,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenPage: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** 初めに見せるコミット。null なら、すべての変更を見せる */
    initialCommit: String? = null,
    /** 初めに、コミットの一覧を開く */
    startsWithCommits: Boolean = false,
) {
    val commits by commitsViewModel.state.collectAsStateWithLifecycle()
    val talks by talkViewModel.state.collectAsStateWithLifecycle()
    // 画面に戻ったときに、差分は読み直さない。読み直すと、読んでいる位置と開いた行が消える
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        commitsViewModel.refresh(byUser = false)
        talkViewModel.refresh(byUser = false)
    }
    val markdownActions =
        remember(talkViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { talkViewModel.refresh(byUser = false) }, markdownRenderers)
        }
    val picking = rememberRangeState(initialCommit, startsWithCommits)
    val picker = picking.pickerOf(commits.commits)
    val shown = picking.range
    // 範囲を変えて戻したときに、見ていた位置を保つ
    rememberSaveableStateHolder().SaveableStateProvider("$shown") {
        if (shown == null) {
            val viewModel = viewModelOf(DiffSubject.Pull(pull))
            val state by viewModel.state.collectAsStateWithLifecycle()
            DiffScreen(
                state,
                talks,
                onPerform = {
                    if (it == DiffAction.Load) commitsViewModel.refresh(byUser = false)
                    viewModel.perform(it)
                },
                talkViewModel::perform,
                onReloadTalks = {
                    markdownActions.retry()
                    talkViewModel.refresh(byUser = true)
                },
                onBack,
                onOpenReview,
                onOpenRecheck,
                onOpenInBrowser,
                onCopy,
                markdownActions,
                modifier,
                picker = picker,
            )
        } else {
            CommitRoute(
                viewModelOf(shown.subjectIn(pull)),
                onBack,
                onOpenPage,
                onOpenInBrowser,
                onShare,
                onCopy,
                markdownRenderers,
                modifier,
                picker,
            )
        }
    }
    if (picking.isChoosing) {
        val onRetry = { commitsViewModel.refresh(byUser = true) }
        CommitsSheet(commits, shown, onRetry, onPick = picking::pick, onClose = picking::close)
    }
}

/** 差分で見るコミットの範囲と、それを選ぶ一覧の開閉 */
@Stable
private class RangeState(
    range: MutableState<CommitRange?>,
    isChoosing: MutableState<Boolean>,
) {
    /** null なら、すべての変更を見る */
    var range by range
        private set
    var isChoosing by isChoosing
        private set

    fun pick(range: CommitRange?) {
        this.range = range
        isChoosing = false
    }

    fun close() {
        isChoosing = false
    }

    fun pickerOf(commits: List<Commit>?) =
        CommitPicker(PickedCommits(commits, range), onChoose = { isChoosing = true }, onPick = ::pick)
}

@Composable
private fun rememberRangeState(
    initialCommit: String?,
    startsWithCommits: Boolean,
): RangeState {
    val range =
        rememberSaveable(stateSaver = CommitRange.Saver) { mutableStateOf(initialCommit?.let(::CommitRange)) }
    val isChoosing = rememberSaveable { mutableStateOf(startsWithCommits) }
    return remember(range, isChoosing) { RangeState(range, isChoosing) }
}
