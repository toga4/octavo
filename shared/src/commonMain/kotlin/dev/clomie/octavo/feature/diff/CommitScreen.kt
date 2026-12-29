package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.PlacedName
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.LoadingBox
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.HeaderFrame
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import kotlin.time.Clock
import kotlin.time.Instant

/** [viewModel] は、[DiffSubject.Pull] のほかの差分を読む */
@Composable
fun CommitRoute(
    viewModel: DiffViewModel,
    onBack: () -> Unit,
    onOpen: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** 比べている 2 つのブランチの、新しい PR を書く画面を開く。null なら、ボタンを出さない */
    onCreatePull: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val markdownActions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.perform(DiffAction.Load) }, markdownRenderers)
        }
    val panels = rememberDiffPanelState()
    DiffLayers(panels, panel = { panels.Files(it.range, state, viewModel::perform) }, modifier) {
        CommitScreen(
            state,
            viewModel::perform,
            onOpen,
            onOpenInBrowser,
            onCopy,
            onOpenFiles = { panels.open(DiffPanel.Files) },
            frame = { _, find, content ->
                CommitFrame(state, find, onBack, onOpen, onShare, onCopy, onCreatePull, content)
            },
            markdownActions,
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        )
    }
}

/** コミットの画面から移る先 */
sealed interface CommitPage {
    data object Repository : CommitPage

    /** 見ているコミットの、CI の結果 */
    data class Checks(
        val sha: String,
    ) : CommitPage

    data class Pull(
        val ref: PullRequestRef,
    ) : CommitPage

    /** [commit] のファイルにある名前の、定義と参照元 */
    data class References(
        val name: PlacedName,
        val commit: String,
    ) : CommitPage

    /** 同じリポジトリの、別のコミット */
    data class Commit(
        val sha: String,
    ) : CommitPage
}

/** PR の外で開いた、1 つのコミットの題名などと、加えた変更。2 つの版の比較も、見出しだけを変えて見せる */
@Composable
fun CommitScreen(
    state: DiffUiState,
    onPerform: (DiffAction) -> Unit,
    onOpen: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenFiles: () -> Unit,
    /** 差分の上に置く見出し */
    frame: HeaderFrame,
    markdownActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val listState = rememberDiffListState(state.display.lineDisplay)
    val textSelection = remember { SelectionState() }
    Box(modifier.fillMaxSize()) {
        val find = rememberFindControl(state, onPerform)
        frame(HeaderShape.Whole, find) {
            Column {
                state.progress.error?.let { ErrorRow(it, onRetry = { onPerform(DiffAction.Load) }) }
                LoadingBox(state.progress.isLoading && !state.showsOnlyTitle, Modifier.weight(1f)) {
                    FileList(
                        state,
                        talks = null,
                        writingTo = null,
                        listState,
                        textSelection,
                        onPerform,
                        onOpenInBrowser,
                        onCopy,
                        onFindReferences = { onOpen(CommitPage.References(it, state.headCommit)) },
                        markdownActions,
                        talkSlot = { _, _, _ -> },
                    ) {
                        if (state.subject is DiffSubject.Comparison) {
                            ComparisonHeading(state, state.subject, onOpen, onOpenInBrowser)
                        } else {
                            CommitHeading(state, isInPull = false, onOpen, onCopy, markdownActions, now)
                        }
                    }
                    if (find != null && state.found.isOpen) {
                        FindMover(find)
                    } else {
                        CommitToolbar(
                            state,
                            listState,
                            onOpenFiles,
                            onHideWhitespace = { onPerform(DiffAction.HideWhitespace(it)) },
                            Modifier.align(Alignment.BottomEnd),
                        )
                    }
                }
            }
        }
    }
}

/** PR の外で開いたコミットと比較の、見出しと中身 */
@Composable
internal fun CommitFrame(
    state: DiffUiState,
    find: FindControl?,
    onBack: () -> Unit,
    onOpen: (CommitPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    onCreatePull: (() -> Unit)?,
    content: @Composable () -> Unit,
) = Column {
    if (find != null && state.found.isOpen) {
        FindBar(find)
    } else {
        CommitBar(state, find, onBack, onOpen, onShare, onCopy, onCreatePull)
    }
    Box(Modifier.weight(1f)) { content() }
}

@Composable
private fun CommitBar(
    state: DiffUiState,
    find: FindControl?,
    onBack: () -> Unit,
    onOpen: (CommitPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    onCreatePull: (() -> Unit)?,
) = TopBar(
    onBack,
    buttons = {
        if (onCreatePull != null && state.comparison?.canCreatePull == true) {
            GlyphButton(Glyph.Open, "Create pull request", onCreatePull)
        }
        find?.let { FindButton(it) }
        ShareButton(SharedLink(state.subject.url, state.shareTitle), onShare)
    },
) {
    // 番号は押せる広さを持つため、間を足さない
    Row(verticalAlignment = Alignment.CenterVertically) {
        RepositoryName(
            state.subject.repository,
            onOpen = { onOpen(CommitPage.Repository) },
            Modifier.weight(1f, fill = false),
        )
        if (state.subject is DiffSubject.Commit) CommitNumber(state.headCommit, onCopy)
    }
}

/** 差分を読むまでは、題名の代わりにリポジトリの名前を使う */
private val DiffUiState.shareTitle: String
    get() =
        when (subject) {
            is DiffSubject.Comparison -> "${subject.before}...${subject.after}"
            else -> title.ifEmpty { "${subject.repository}" }
        }
