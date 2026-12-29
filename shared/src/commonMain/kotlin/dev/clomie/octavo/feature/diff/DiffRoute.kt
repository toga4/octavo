package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.find.HeaderFrame
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.talk.TalkViewModel

/** PR の差分のタブの中身。すべての変更か、選んだコミットの変更を見せる */
@Composable
fun DiffRoute(
    pull: PullRequestRef,
    commitsViewModel: CommitsViewModel,
    talkViewModel: TalkViewModel,
    /** 対象ごとに別の ViewModel を渡す。範囲を変えて戻したときに、読んでいた位置と付けた印を残すためである */
    viewModelOf: @Composable (DiffSubject) -> DiffViewModel,
    /** 概要で見せている、マージする先のブランチ。まだ読んでいなければ null */
    base: String?,
    frame: HeaderFrame,
    /** 開いたパネルを見せる [DiffPanels] と、同じものを渡す */
    panels: DiffPanelState,
    /** 移る場所。移ったら [onShowPlace] を呼ぶ */
    place: DiffPlace?,
    onShowPlace: () -> Unit,
    writing: Writing,
    /** 会話の文でできる操作。ほかのタブと共有する */
    talkActions: MarkdownActions,
    onOpenReview: (commit: String) -> Unit,
    onOpenPage: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val commits by commitsViewModel.state.collectAsStateWithLifecycle()
    val talks by talkViewModel.state.collectAsStateWithLifecycle()
    FollowCommits(talks.headCommit, commitsViewModel::show, onReturn = { commitsViewModel.refresh(byUser = false) })
    val picking = rememberRangeState(place)
    LaunchedEffect(place) { place?.let(picking::show) }
    val picker = picking.pickerOf(commits)
    val shown = picking.range
    val viewModel = viewModelOf(shown.subjectIn(pull))
    LaunchedEffect(viewModel) { viewModel.open() }
    ShowPlace(place, isReady = place?.range == shown, viewModel::perform, onShowPlace)
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 範囲を変えて戻したときに、見ていた位置を保つ
    rememberSaveableStateHolder().SaveableStateProvider("$shown") {
        if (shown == null) {
            val onPerform = { action: DiffAction ->
                if (action == DiffAction.Load) commitsViewModel.refresh(byUser = false)
                viewModel.perform(action)
            }
            FollowBase(base, state, onReload = { onPerform(DiffAction.Load) })
            DiffScreen(
                state,
                talks,
                writing,
                picker,
                frame,
                onPerform,
                talkViewModel::perform,
                onReloadTalks = {
                    talkActions.retry()
                    talkViewModel.refresh(byUser = true)
                },
                onOpenPanel = { panels.open(it, shown) },
                onOpenReview,
                onOpenPage,
                onOpenInBrowser,
                onCopy,
                talkActions,
                modifier,
            )
        } else {
            val commitActions =
                remember(viewModel, onCopy, markdownRenderers) {
                    MarkdownActions(onCopy, onReload = { viewModel.perform(DiffAction.Load) }, markdownRenderers)
                }
            CommitScreen(
                state,
                viewModel::perform,
                onOpenPage,
                onOpenInBrowser,
                onCopy,
                onOpenFiles = { panels.open(DiffPanel.Files, shown) },
                frame,
                commitActions,
                modifier,
                picker = picker,
            )
        }
    }
    RangeSheet(picking, commits, onRetry = { commitsViewModel.refresh(byUser = true) })
}

/** コミットの一覧を、PR の先端 [headCommit] に合わせる。差分は、読んでいる位置と開いた行が消えるため、読み直さない */
@Composable
private fun FollowCommits(
    headCommit: String,
    onShow: (headCommit: String) -> Unit,
    onReturn: () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    val currentOnReturn by rememberUpdatedState(onReturn)
    LaunchedEffect(headCommit) { currentOnShow(headCommit) }
    // レビューを送って戻ると、前回のレビューのコミットが変わる
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { currentOnReturn() }
}

/** 差分で見るコミットの範囲を選ぶ一覧 */
@Composable
private fun RangeSheet(
    picking: RangeState,
    commits: CommitsUiState,
    onRetry: () -> Unit,
) {
    if (picking.isChoosing) {
        CommitsSheet(commits, picking.range, onRetry, onPick = picking::pick, onClose = picking::close)
    }
}

/** マージする先を変えると、差分とコミットがまるごと変わり、読んでいた位置に意味が無くなる。そのため、差分を読み直す */
@Composable
private fun FollowBase(
    base: String?,
    state: DiffUiState,
    onReload: () -> Unit,
) {
    val currentOnReload by rememberUpdatedState(onReload)
    LaunchedEffect(base, state.base) { if (state.isAgainstOtherThan(base)) currentOnReload() }
}

/** [place] の範囲を見せてから ([isReady])、その中の場所へ移る */
@Composable
private fun ShowPlace(
    place: DiffPlace?,
    isReady: Boolean,
    onPerform: (DiffAction) -> Unit,
    onShow: () -> Unit,
) {
    val currentOnPerform by rememberUpdatedState(onPerform)
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(place, isReady) {
        if (place == null || !isReady) return@LaunchedEffect
        place.position?.let { currentOnPerform(DiffAction.Show(it)) }
        place.anchor?.let { currentOnPerform(DiffAction.ShowLinked(it)) }
        currentOnShow()
    }
}

/** この場所を見せるコミットの範囲。すべての変更なら null */
private val DiffPlace.range: CommitRange? get() = commit?.let { CommitRange(it) }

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

    fun show(place: DiffPlace) {
        range = place.range
        isChoosing = place.showsCommits
    }

    fun close() {
        isChoosing = false
    }

    fun pickerOf(commits: CommitsUiState) =
        CommitPicker(
            PickedCommits(commits.commits, range, commits.reviewed),
            onChoose = { isChoosing = true },
            onPick = ::pick,
        )
}

@Composable
private fun rememberRangeState(initial: DiffPlace?): RangeState {
    val range = rememberSaveable(stateSaver = CommitRange.Saver) { mutableStateOf(initial?.range) }
    val isChoosing = rememberSaveable { mutableStateOf(initial?.showsCommits == true) }
    return remember(range, isChoosing) { RangeState(range, isChoosing) }
}
