package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkBubble
import dev.clomie.octavo.core.talk.TalkEditor
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.TalkViewModel
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun DiffRoute(
    viewModel: DiffViewModel,
    talkViewModel: TalkViewModel,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    // 画面に戻ったときに、差分は読み直さない。読み直すと、読んでいる位置と開いた行が消える
    val state by viewModel.state.collectAsStateWithLifecycle()
    val talks by talkViewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { talkViewModel.refresh(byUser = false) }
    val markdownActions =
        remember(talkViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { talkViewModel.refresh(byUser = false) }, markdownRenderers)
        }
    DiffScreen(
        state,
        talks,
        viewModel::perform,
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
    )
}

@Composable
fun DiffScreen(
    state: DiffUiState,
    talks: TalkUiState,
    onPerform: (DiffAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onReloadTalks: () -> Unit,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    var panel by rememberSaveable { mutableStateOf<DiffPanel?>(null) }
    // 一覧やコメントを開いて戻ったときに、見ていた位置を保つ
    val listState = rememberDiffListState(state.display.lineDisplay)
    val treeState = rememberFileTreeState()
    // 選ぶ行を変えても、書きかけの文を残す
    val draft = rememberTextFieldState()
    val writing = rememberWriting(talks.opened, talks.sentTo, onFinish = { onPerformTalk(TalkAction.DraftCleared) })
    // コメントを保存できてから、書きかけの文を空にする
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(state.isNoteSaved) {
        if (!state.isNoteSaved) return@LaunchedEffect
        draft.clearText()
        currentOnPerform(NoteAction.DraftCleared)
    }
    // 入力欄は 1 つだけ開く。会話への入力欄を開いたら、選んだ行を外す。書きかけのコメントは残る
    LaunchedEffect(writing.to) {
        if (writing.to != null) currentOnPerform(NoteAction.ClearSelection)
    }
    val codeStyle = rememberCodeMetrics(state.display.codeSize).style
    // パネルは画面の遷移と同じ動きで開閉し、「戻る」の操作でも閉じる
    val layers = remember(panel) { listOfNotNull(DiffLayer.Lines, panel?.let(DiffLayer::Panel)) }
    ScreenNavDisplay(layers, onBack = { panel = null }, modifier) { layer ->
        when (layer) {
            DiffLayer.Lines -> {
                DiffBody(
                    state,
                    talks,
                    listState,
                    draft,
                    writing,
                    onPerform,
                    onPerformTalk,
                    onReloadTalks,
                    onBack,
                    onOpenReview,
                    onOpenRecheck,
                    onOpenInBrowser,
                    onCopy,
                    onOpenPanel = { panel = it },
                    markdownActions,
                ) { talk, showsCode, place ->
                    TalkBubble(talk, showsCode, codeStyle, writing::start, onPerformTalk, markdownActions, now, place)
                }
            }

            is DiffLayer.Panel -> {
                PanelContent(
                    layer.panel,
                    talks.ref.number,
                    state,
                    treeState,
                    onPerform,
                    onCopy,
                    onClose = { panel = null },
                )
            }
        }
    }
}

@Composable
private fun PanelContent(
    panel: DiffPanel,
    pullNumber: Int,
    state: DiffUiState,
    treeState: FileTreeState,
    onPerform: (DiffAction) -> Unit,
    onCopy: (String) -> Unit,
    onClose: () -> Unit,
) = when (panel) {
    DiffPanel.Files -> {
        DiffFilesPanel(
            state = state,
            treeState = treeState,
            onSelect = {
                onPerform(DiffAction.Show(DiffPosition(it)))
                onClose()
            },
            onToggleView = { onPerform(DiffAction.ToggleViewed(it)) },
            onShowTree = { onPerform(DiffAction.ShowFileTree(it)) },
            onClose = onClose,
        )
    }

    DiffPanel.Notes -> {
        NotesPanel(pullNumber, state.orderedNotes, state.failures, onPerform, onCopy, onClose)
    }
}

@Composable
private fun DiffBody(
    state: DiffUiState,
    talks: TalkUiState,
    listState: DiffListState,
    draft: TextFieldState,
    writing: Writing,
    onPerform: (DiffAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onReloadTalks: () -> Unit,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenPanel: (DiffPanel) -> Unit,
    markdownActions: MarkdownActions,
    talkSlot: TalkSlot,
) {
    val anchor = state.selectionAnchor.takeIf { writing.to == null }
    // 一覧に戻るたびに、新しい選択を始める。選んだ文字は、入力欄へ入れるために、一覧と入力欄が共有する
    val textSelection = remember { SelectionState() }
    val talkEditorSize = writing.rememberSize()
    val noteEditorSize = if (anchor == null) null else rememberEditorSize()
    val shownTalks = remember(talks, state.headCommit) { talks.talksAt(state.headCommit) }
    val onReload = {
        onPerform(DiffAction.Load)
        onReloadTalks()
    }
    // 入力欄を広げている間は、差分を隠す。見ていた位置は listState に残る
    val showsDiff = (talkEditorSize ?: noteEditorSize)?.isExpanded != true
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsDiff) {
            TitleBar(talks.ref.number, state, onBack, onOpenRecheck)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        state.progress.error?.let { ErrorRow(it, onReload) }
        talks.progress.error?.let { ErrorRow(it, onReloadTalks) }
        if (showsDiff) {
            Box(Modifier.weight(1f)) {
                FileList(
                    state,
                    shownTalks,
                    writing.to,
                    listState,
                    textSelection,
                    onPerform,
                    onOpenInBrowser,
                    onCopy,
                    talkSlot,
                )
                if (state.progress.isLoading) LoadingIcon(Modifier.align(Alignment.Center))
                if (anchor == null && writing.to == null) {
                    FloatingActions(state, talks, listState, onPerform, onReload, onOpenPanel, onOpenReview)
                }
            }
        }
        if (talkEditorSize != null) {
            TalkEditor(talks, writing, talkEditorSize, onSend = {}, onPerformTalk, markdownActions)
        }
        if (anchor != null && noteEditorSize != null) {
            LineNoteEditor(state, anchor, draft, noteEditorSize, textSelection, onPerform)
        }
    }
}

/** 差分の上に浮かせる操作。入力欄を開いている間は、書いている行が外れたり隠れたりしないように見せない */
@Composable
private fun BoxScope.FloatingActions(
    state: DiffUiState,
    talks: TalkUiState,
    listState: DiffListState,
    onPerform: (DiffAction) -> Unit,
    onReload: () -> Unit,
    onOpenPanel: (DiffPanel) -> Unit,
    onOpenReview: (commit: String) -> Unit,
) {
    if (state.isOlderThan(talks.headCommit) && !state.progress.isLoading) {
        NewCommitButton(onReload, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
    }
    DiffToolbar(
        state,
        talks.unresolved?.size,
        listState,
        onOpenPanel,
        onOpenReview = { onOpenReview(state.headCommit) },
        onShowTalks = { onPerform(DiffAction.ShowTalks(it)) },
        Modifier.align(Alignment.BottomEnd),
    )
}

/** 選んだ行に付ける、自分のコメントの入力欄 */
@Composable
private fun LineNoteEditor(
    state: DiffUiState,
    anchor: NoteAnchor,
    draft: TextFieldState,
    size: EditorSize,
    textSelection: SelectionState,
    onPerform: (DiffAction) -> Unit,
) = NoteEditor(
    state.selection?.path.orEmpty(),
    anchor,
    draft,
    size,
    state.isSavingNote,
    state.people.takeIf { state.isMine == false },
    textSelection,
    rememberCodeMetrics(state.display.codeSize).style,
    onPerform,
)

/** 差分の上に重ねる画面の並び。先頭は差分で、パネルを開くと、その上に重なる */
private sealed interface DiffLayer {
    data object Lines : DiffLayer

    data class Panel(
        val panel: DiffPanel,
    ) : DiffLayer
}

/** 差分に重ねて開く画面 */
internal enum class DiffPanel { Files, Notes }

@Composable
internal fun LoadingIcon(modifier: Modifier = Modifier) {
    GlyphIcon(Glyph.Running, "読み込み中", modifier, size = 24.dp, tint = OctavoTheme.colors.subtle)
}

@Composable
private fun TitleBar(
    pullNumber: Int,
    state: DiffUiState,
    onBack: () -> Unit,
    onOpenRecheck: () -> Unit,
) {
    // ほかの人の PR へのコメントは、会話で追える
    val canRecheck = state.isMine == true
    Row(Modifier.padding(end = if (canRecheck) 2.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)) {
                    append("#$pullNumber ")
                }
                append(state.title)
            },
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (canRecheck) {
            Text(
                "再確認",
                style = OctavoTheme.type.body.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                color = OctavoTheme.colors.subtle,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onOpenRecheck)
                        .heightIn(min = 40.dp)
                        .wrapContentHeight()
                        .padding(horizontal = 10.dp),
            )
        }
    }
}
