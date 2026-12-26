package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.checks.ChecksLine
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.HeaderFrame
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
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
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val markdownActions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.perform(DiffAction.Load) }, markdownRenderers)
        }
    CommitScreen(
        state,
        viewModel::perform,
        onOpen,
        onOpenInBrowser,
        onCopy,
        frame = { _, content -> CommitFrame(state, onBack, onOpen, onShare, onCopy, content) },
        markdownActions,
        modifier,
    )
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

    /** 同じリポジトリの、別のコミット */
    data class Commit(
        val sha: String,
    ) : CommitPage
}

/** 1 つのコミットの題名などと、加えた変更。続いたコミットと、2 つの版の比較も、見出しだけを変えて見せる。確認済みの印とコメントは付けない */
@Composable
fun CommitScreen(
    state: DiffUiState,
    onPerform: (DiffAction) -> Unit,
    onOpen: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    /** 差分の上に置く見出し */
    frame: HeaderFrame,
    markdownActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
    /** PR の中で開いたときに、見るコミットを、差分の上の行で選ぶ */
    picker: CommitPicker? = null,
) {
    var showsFiles by rememberSaveable { mutableStateOf(false) }
    // ファイルの一覧を開いて戻ったときに、見ていた位置を保つ
    val listState = rememberDiffListState(state.display.lineDisplay)
    val treeState = rememberFileTreeState()
    val layers = remember(showsFiles) { if (showsFiles) CommitLayer.entries else listOf(CommitLayer.Lines) }
    ScreenNavDisplay(layers, onBack = { showsFiles = false }, modifier) { layer ->
        when (layer) {
            CommitLayer.Lines -> {
                CommitBody(
                    state,
                    listState,
                    onPerform,
                    onOpenInBrowser,
                    onCopy,
                    onOpenFiles = { showsFiles = true },
                    picker,
                    frame,
                ) {
                    when (state.subject) {
                        is DiffSubject.Comparison -> {
                            ComparisonHeading(state, state.subject, onOpen, onOpenInBrowser)
                        }

                        is DiffSubject.Range -> {
                            if (picker != null) RangeHeading(state, picker)
                        }

                        is DiffSubject.Commit, is DiffSubject.Pull -> {
                            CommitHeading(state, isInPull = picker != null, onOpen, onCopy, markdownActions, now)
                        }
                    }
                }
            }

            CommitLayer.Files -> {
                DiffFilesPanel(
                    state = state,
                    treeState = treeState,
                    onSelect = {
                        onPerform(DiffAction.Show(DiffPosition(it)))
                        showsFiles = false
                    },
                    onToggleView = {},
                    onShowTree = { onPerform(DiffAction.ShowFileTree(it)) },
                    onClose = { showsFiles = false },
                )
            }
        }
    }
}

/** 差分と、その上に重ねるファイルの一覧 */
private enum class CommitLayer { Lines, Files }

@Composable
private fun CommitBody(
    state: DiffUiState,
    listState: DiffListState,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenFiles: () -> Unit,
    picker: CommitPicker?,
    frame: HeaderFrame,
    heading: @Composable () -> Unit,
) {
    val textSelection = remember { SelectionState() }
    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        frame(false) {
            Column {
                picker?.let { CommitRangeBar(it) }
                state.progress.error?.let { ErrorRow(it, onRetry = { onPerform(DiffAction.Load) }) }
                Box(Modifier.weight(1f)) {
                    FileList(
                        state,
                        talks = null,
                        writingTo = null,
                        listState,
                        textSelection,
                        onPerform,
                        onOpenInBrowser,
                        onCopy,
                        talkSlot = { _, _, _ -> },
                        heading = heading,
                    )
                    if (state.progress.isLoading) LoadingIcon(Modifier.align(Alignment.Center))
                    CommitToolbar(state, listState, onOpenFiles, Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }
}

/** PR の外で開いたコミットと比較の、見出しと中身 */
@Composable
internal fun CommitFrame(
    state: DiffUiState,
    onBack: () -> Unit,
    onOpen: (CommitPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    content: @Composable () -> Unit,
) = Column {
    CommitBar(state, onBack, onOpen, onShare, onCopy)
    HorizontalDivider(color = OctavoTheme.colors.line)
    Box(Modifier.weight(1f)) { content() }
}

@Composable
private fun CommitBar(
    state: DiffUiState,
    onBack: () -> Unit,
    onOpen: (CommitPage) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
) {
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            RepositoryName(
                state.subject.repository,
                onOpen = { onOpen(CommitPage.Repository) },
                Modifier.weight(1f, fill = false),
            )
            if (state.subject is DiffSubject.Commit) CommitNumber(state.headCommit, onCopy)
        }
        ShareButton(SharedLink(state.subject.url, state.shareTitle), onShare)
    }
}

/** 差分を読むまでは、題名の代わりにリポジトリの名前を使う */
private val DiffUiState.shareTitle: String
    get() =
        when (subject) {
            is DiffSubject.Comparison -> "${subject.before}...${subject.after}"
            else -> title.ifEmpty { "${subject.repository}" }
        }

/** コミットの番号。押すと、省かない番号をコピーする */
@Composable
private fun CommitNumber(
    sha: String,
    onCopy: (String) -> Unit,
) {
    if (sha.isEmpty()) return
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clickable(onClickLabel = "コミットの番号をコピー", role = Role.Button) { onCopy(sha) }
                .heightIn(min = 40.dp)
                .padding(horizontal = 8.dp),
    ) {
        Text(sha.shortCommit(), style = OctavoTheme.type.code(12.sp), color = colors.accent, maxLines = 1)
        GlyphIcon(Glyph.Copy, null, size = 12.dp, tint = colors.accent)
    }
}

/** コミットの題名と文・書いた人・CI の結果と、このコミットを含む PR・親のコミット */
@Composable
private fun CommitHeading(
    state: DiffUiState,
    /** 上の見出しが PR のものなら、番号をここに置く。題名は、見るコミットを選ぶ行にある */
    isInPull: Boolean,
    onOpen: (CommitPage) -> Unit,
    onCopy: (String) -> Unit,
    markdownActions: MarkdownActions,
    now: Instant,
) {
    val commit = state.commit
    Column(Modifier.padding(vertical = 8.dp)) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            if (!isInPull) Text(state.title, style = OctavoTheme.type.title)
            if (commit == null) return@Column
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IdentityLine(commit.author, commit.committedAt, now, Modifier.weight(1f)) {}
                if (isInPull) CommitNumber(state.headCommit, onCopy)
                ChangeCount(state.files.sumOf { it.file.additions }, state.files.sumOf { it.file.deletions })
            }
            if (commit.message.isNotEmpty()) {
                MarkdownView(commit.message, markdownActions, Modifier.padding(top = 2.dp, bottom = 8.dp))
            }
        }
        if (commit != null && state.subject is DiffSubject.Commit) CommitFacts(commit, state.subject, onOpen)
    }
}

/** CI の結果と、このコミットを含む PR・親のコミット */
@Composable
private fun CommitFacts(
    commit: CommitDetail,
    subject: DiffSubject.Commit,
    onOpen: (CommitPage) -> Unit,
) {
    val colors = OctavoTheme.colors
    // PR の中から開いたときは、戻るとその PR が出る
    val pulls = commit.pulls.filterNot { subject.pull?.isSameAs(it.ref) == true }
    if (commit.checks.isEmpty && pulls.isEmpty() && commit.parents.isEmpty()) return
    FactPanel {
        if (!commit.checks.isEmpty) {
            val tint =
                when {
                    commit.checks.failed.isNotEmpty() -> colors.removed
                    commit.checks.isPassed -> colors.added
                    else -> colors.subtle
                }
            val onOpenChecks = { onOpen(CommitPage.Checks(subject.sha)) }
            ChecksLine(commit.checks, tint, failure = colors.removed, Modifier.clickable(onClick = onOpenChecks))
        }
        pulls.forEach { pull ->
            FactRow(
                pull.state.glyph,
                pull.state.color(colors),
                pull.title,
                "#${pull.ref.number}",
                onClick = { onOpen(CommitPage.Pull(pull.ref)) },
            )
        }
        commit.parents.forEach { parent ->
            FactRow(
                Glyph.Commit,
                colors.subtle,
                parent.title,
                "親 ${parent.sha.shortCommit()}",
                onClick = { onOpen(CommitPage.Commit(parent.sha)) },
            )
        }
    }
}
