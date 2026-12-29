package dev.clomie.octavo.feature.file

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.code.lineText
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.LineDisplayButton
import dev.clomie.octavo.core.design.LoadingBox
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PlaceText
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.rememberFindControl
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.HeadingJump
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.OutlineButton
import dev.clomie.octavo.core.markdown.rememberHeadingJump
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.platform.SharedLink
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun FileRoute(
    viewModel: FileViewModel,
    editViewModel: LineEditViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    /** 開いたものがフォルダーだった */
    onOpenFolder: (CodePlace) -> Unit,
    /** 別の行か、前の時点のファイルを、今の画面に重ねて開く */
    onOpenNext: (FileStart) -> Unit,
    onOpenCommit: (RepositoryRef, sha: String) -> Unit,
    onOpenHistory: (CodePlace) -> Unit,
    /** 直した行をコミットした、新しいブランチから PR を作る */
    onCreatePull: (base: String?, head: String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** 文書の中で、初めに見せる見出し */
    initialHeading: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnOpenFolder by rememberUpdatedState(onOpenFolder)
    LaunchedEffect(state.folder) { state.folder?.let { currentOnOpenFolder(it) } }
    val currentOnOpenNext by rememberUpdatedState(onOpenNext)
    LaunchedEffect(state.next) {
        state.next?.let {
            currentOnOpenNext(it)
            viewModel.perform(FileAction.NextOpened)
        }
    }
    val edit by editViewModel.state.collectAsStateWithLifecycle()
    val currentOnCreatePull by rememberUpdatedState(onCreatePull)
    LaunchedEffect(edit.committed) {
        val committed = edit.committed ?: return@LaunchedEffect
        editViewModel.perform(LineEditAction.Shown)
        if (committed.isNewBranch) {
            viewModel.perform(FileAction.ClearSelection)
            currentOnCreatePull(viewModel.state.value.place.revision, committed.branch)
        } else {
            viewModel.showCommitted(committed.commit)
        }
    }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = viewModel::load, markdownRenderers)
        }
    FileScreen(
        state,
        edit,
        viewModel::perform,
        editViewModel::perform,
        onReload = {
            actions.retry()
            viewModel.load()
        },
        onBack,
        onOpenRepository,
        onOpenHistory,
        onOpenCommit = { onOpenCommit(state.place.repository, it) },
        onOpenInBrowser,
        onShare,
        onCopy,
        actions,
        modifier,
        initialHeading,
    )
}

/** 1 つのファイル。元の文か、整えた文書か、画像を見せる */
@Composable
fun FileScreen(
    state: FileUiState,
    edit: LineEditUiState,
    onPerform: (FileAction) -> Unit,
    onEdit: (LineEditAction) -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenHistory: (CodePlace) -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialHeading: String? = null,
    now: Instant = Clock.System.now(),
) {
    val document = state.shownDocument
    val jump = rememberHeadingJump(listOfNotNull(document?.url), document?.blocks, initialHeading)
    val documentActions = remember(actions, jump) { actions.with(jump) }
    val search = document?.let { rememberDocumentSearch(it, documentActions) }
    // 整えた文書を見たり、行を直す欄を広げたりして戻ったときに、見ていた行を保つ
    val lines = rememberLazyListState()
    val editorSize = if (edit.draft == null) null else rememberEditorSize()
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        if (editorSize?.isExpanded != true) {
            val inCode = rememberFindControl(state.found, HINT) { onPerform(FileAction.Find(it)) }
            val find = search?.control ?: inCode.takeIf { state.canFind }
            if (find?.finding?.isOpen == true) {
                FindBar(find)
            } else {
                FileHeader(
                    state,
                    find,
                    jump,
                    onPerform,
                    onBack,
                    onOpenRepository,
                    { onOpenHistory(state.place) },
                    onShare,
                )
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
            state.progress.error?.let { ErrorRow(it, onReload) }
            LoadingBox(state.progress.isLoading, Modifier.weight(1f)) {
                FileBody(
                    state,
                    lines,
                    kept = edit.draft?.lines?.last ?: state.usages?.number,
                    search,
                    // 直している間に別の行を押しても、選んだ行を変えない
                    onPerform = { if (edit.draft == null || it !is FileAction.SelectLine) onPerform(it) },
                    onOpenInBrowser = { onOpenInBrowser(state.webUrl) },
                    onCopy,
                    onOpenCommit,
                    now,
                )
                if (find != null) FindMover(find)
            }
        }
        if (edit.draft != null && editorSize != null) {
            LineEditor(edit, edit.draft, editorSize, rememberCodeMetrics(state.display.codeSize).style, onEdit)
        } else {
            FileSelectionBar(state, onPerform, onEdit, onCopy)
        }
        state.usages?.let { UsagesPanel(it, onPerform, Modifier.fillMaxHeight(PANEL_HEIGHT)) }
    }
}

/** 選んだ行があれば、その行に使う操作を並べる */
@Composable
private fun FileSelectionBar(
    state: FileUiState,
    onPerform: (FileAction) -> Unit,
    onEdit: (LineEditAction) -> Unit,
    onCopy: (String) -> Unit,
) {
    val selection = state.selection ?: return
    SelectionBar(
        state.place.path,
        selection,
        onEdit = state.file?.takeIf { it.canCommit }?.let { { onEdit(LineEditAction.Open(it, selection)) } },
        onCopyLink = { onCopy(state.permalink()) },
        onCopyBranchLink = state.branchLink()?.let { link -> { onCopy(link) } },
        onCopyCode = { onCopy(state.selectedCode()) },
        onClose = { onPerform(FileAction.ClearSelection) },
    )
}

/** 整えた文書の中の検索 */
@Composable
private fun rememberDocumentSearch(
    document: Document,
    actions: MarkdownActions,
) = rememberMarkdownSearch(listOf(FindableItem("document", listOf(document.blocks))), HINT, actions)

@Composable
private fun RevisionLabel(
    revision: Revision,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    GlyphIcon(revision.glyph, null, size = 12.dp, tint = OctavoTheme.colors.subtle)
    PlaceText(revision.label)
}

@Composable
private fun FileHeader(
    state: FileUiState,
    /** 中を探す操作。探せる中身が無ければ null */
    find: FindControl?,
    jump: HeadingJump,
    onPerform: (FileAction) -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenHistory: () -> Unit,
    onShare: (SharedLink) -> Unit,
) {
    Column {
        TopBar(
            onBack,
            buttons = {
                OutlineButton(jump)
                if (find != null) FindButton(find)
                if (state.hasViews) ViewButton(state, onPerform)
                if (state.canFind) {
                    BlameButton(isOn = state.view == FileView.Blame) { onPerform(FileAction.SelectView(it)) }
                    LineDisplayButton(
                        state.display.fileDisplay,
                        onChange = { onPerform(FileAction.SelectLineDisplay(it)) },
                    )
                }
                GlyphButton(Glyph.History, "History", onOpenHistory, glyphSize = 17.dp)
                ShareButton(SharedLink(state.webUrl, state.place.name), onShare)
            },
        ) {
            RepositoryName(state.place.repository, onOpenRepository, Modifier.weight(1f, fill = false))
            state.revision?.let { RevisionLabel(it, Modifier.weight(1f, fill = false)) }
        }
        PathText(
            state.place.path,
            OctavoTheme.type.heading,
            Modifier.padding(start = ScreenEdge, end = ScreenEdge, bottom = 9.dp),
        )
    }
}

/** 行ごとの最後に変えたコミットを、見せるか隠す */
@Composable
private fun BlameButton(
    isOn: Boolean,
    onSelect: (FileView) -> Unit,
) = GlyphButton(
    Glyph.Blame,
    if (isOn) "Hide blame" else "View blame",
    onClick = { onSelect(if (isOn) FileView.Source else FileView.Blame) },
    modifier = if (isOn) Modifier.background(OctavoTheme.colors.raised, CircleShape) else Modifier,
    glyphSize = 17.dp,
)

/** 整えた見せ方と、元の文を切り替える */
@Composable
private fun ViewButton(
    state: FileUiState,
    onPerform: (FileAction) -> Unit,
) {
    val (glyph, label, next) =
        when {
            state.view == FileView.Preview -> Triple(Glyph.Code, "View code", FileView.Source)
            state.file?.imageUrl != null -> Triple(Glyph.Picture, "View image", FileView.Preview)
            else -> Triple(Glyph.File, "View preview", FileView.Preview)
        }
    GlyphButton(glyph, label, onClick = { onPerform(FileAction.SelectView(next)) }, glyphSize = 17.dp)
}

private const val HINT = "Find in file"

/** 名前の定義と参照元の一覧が占める、ファイルを見せる所の割合 */
private const val PANEL_HEIGHT = 0.45f

/** 選んだ行に使う操作 */
@Composable
private fun SelectionBar(
    path: String,
    selection: LineRange,
    /** コミットできなければ null */
    onEdit: (() -> Unit)?,
    onCopyLink: () -> Unit,
    /** ブランチを見ていなければ null */
    onCopyBranchLink: (() -> Unit)?,
    onCopyCode: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = ScreenEdge, end = 4.dp),
        ) {
            Text(
                placeText(path, lineText(selection.first, selection.last)),
                style = OctavoTheme.type.label,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
            if (onEdit != null) GlyphButton(Glyph.Edit, "Edit", onEdit, glyphSize = 17.dp)
            GlyphButton(Glyph.Link, "Copy permalink", onCopyLink, glyphSize = 17.dp)
            if (onCopyBranchLink != null) {
                GlyphButton(Glyph.Branch, "Copy link on this branch", onCopyBranchLink, glyphSize = 17.dp)
            }
            GlyphButton(Glyph.Copy, "Copy lines", onCopyCode, glyphSize = 17.dp)
            GlyphButton(Glyph.Close, "Clear selection", onClose, glyphSize = 17.dp)
        }
    }
}
