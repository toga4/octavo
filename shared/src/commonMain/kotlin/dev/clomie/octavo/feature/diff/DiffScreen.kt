package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.LoadingBox
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.HeaderFrame
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkBubble
import dev.clomie.octavo.core.talk.TalkUiState
import kotlin.time.Clock
import kotlin.time.Instant

/** PR の差分。すべての変更か、選んだコミットの変更を見せる */
@Composable
fun DiffScreen(
    state: DiffUiState,
    talks: TalkUiState,
    /** 会話への入力欄。欄そのものは、ほかのタブと共有するため、PR の画面が置く */
    writing: Writing,
    /** 見るコミットを、ファイルの上の行で選ぶ */
    picker: CommitPicker,
    /** 差分の上に置く見出し */
    frame: HeaderFrame,
    onPerform: (DiffAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onReloadTalks: () -> Unit,
    onOpenPanel: (DiffPanel) -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenPage: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    /** 会話の文でできる操作 */
    markdownActions: MarkdownActions,
    /** 見出しに見せる、コミットの文でできる操作 */
    commitActions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val listState = rememberDiffListState(state.display.lineDisplay)
    val draft = rememberNoteDraft(state.isNoteSaved, onPerform)
    // 入力欄は 1 つだけ開く。会話への入力欄を開いたら、選んだ行を外す。書きかけのコメントは残る
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(writing.to) {
        if (writing.to != null) currentOnPerform(NoteAction.ClearSelection)
    }
    // 一覧に戻るたびに、新しい選択を始める。選んだ文字は、入力欄へ入れるために、一覧と入力欄が共有する
    val textSelection = remember { SelectionState() }
    val anchor = state.selectionAnchor.takeIf { writing.to == null }
    val editorSize = if (anchor == null) null else rememberEditorSize()
    val onReload = {
        onPerform(DiffAction.Load)
        onReloadTalks()
    }
    val shape =
        when (editorSize?.isExpanded) {
            null -> HeaderShape.Whole

            // 書いている行が、見出しの動きでずれないようにする
            false -> HeaderShape.Tabs

            true -> HeaderShape.Hidden
        }
    val find = rememberFindControl(state, onPerform)
    frame(shape, find) {
        Column(modifier.fillMaxSize()) {
            // すべての変更を見ているときは、ファイルと一緒に送り、差分を広く見せる
            if (state.subject !is DiffSubject.Pull && shape != HeaderShape.Hidden) CommitRangeBar(picker)
            Errors(state, talks, onReload, onReloadTalks)
            // 入力欄を広げている間は、差分を隠す。見ていた位置は listState に残る
            if (shape != HeaderShape.Hidden) {
                LoadingBox(state.progress.isLoading && !state.showsOnlyCommit, Modifier.weight(1f)) {
                    DiffList(
                        state,
                        talks,
                        writing,
                        picker,
                        listState,
                        textSelection,
                        onPerform,
                        onPerformTalk,
                        onOpenPage,
                        onOpenInBrowser,
                        onCopy,
                        markdownActions,
                        commitActions,
                        now,
                    )
                    if (anchor == null && writing.to == null) {
                        FloatingActions(state, talks, find, listState, onPerform, onReload, onOpenPanel, onOpenReview)
                    }
                }
            }
            if (anchor != null && editorSize != null) {
                LineNoteEditor(state, anchor, draft, editorSize, textSelection, onPerform)
            }
        }
    }
}

/** 差分と会話を読めなかったことを見せる。会話は、見せる差分でだけ伝える */
@Composable
private fun Errors(
    state: DiffUiState,
    talks: TalkUiState,
    onReload: () -> Unit,
    onReloadTalks: () -> Unit,
) {
    state.progress.error?.let { ErrorRow(it, onReload) }
    if (state.canComment) talks.progress.error?.let { ErrorRow(it, onReloadTalks) }
}

/** 自分のコメントの、書きかけの文。選ぶ行を変えても残し、コメントを保存できてから空にする */
@Composable
private fun rememberNoteDraft(
    isSaved: Boolean,
    onPerform: (DiffAction) -> Unit,
): TextFieldState {
    val draft = rememberTextFieldState()
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(isSaved) {
        if (!isSaved) return@LaunchedEffect
        draft.clearText()
        currentOnPerform(NoteAction.DraftCleared)
    }
    return draft
}

/** 見るコミットを選ぶ行と、ファイルごとの差分。行の下に、付いた会話を見せる */
@Composable
private fun DiffList(
    state: DiffUiState,
    talks: TalkUiState,
    writing: Writing,
    picker: CommitPicker,
    listState: DiffListState,
    textSelection: SelectionState,
    onPerform: (DiffAction) -> Unit,
    onPerformTalk: (TalkAction) -> Unit,
    onOpenPage: (CommitPage) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownActions: MarkdownActions,
    commitActions: MarkdownActions,
    now: Instant,
) {
    val codeStyle = rememberCodeMetrics(state.display.codeSize).style
    val shownTalks = remember(talks, state.headCommit) { talks.talksAt(state.headCommit) }
    FileList(
        state,
        shownTalks,
        writing.to,
        listState,
        textSelection,
        onPerform,
        onOpenInBrowser,
        onCopy,
        onFindReferences = { onOpenPage(CommitPage.References(it, state.headCommit)) },
        markdownActions,
        talkSlot = { talk, showsCode, place ->
            TalkBubble(talk, showsCode, codeStyle, writing::start, onPerformTalk, markdownActions, now, place)
        },
    ) {
        when (state.subject) {
            is DiffSubject.Commit -> CommitHeading(state, isInPull = true, onOpenPage, onCopy, commitActions, now)
            is DiffSubject.Range -> RangeHeading(state, picker)
            is DiffSubject.Pull, is DiffSubject.Comparison -> CommitRangeBar(picker)
        }
    }
}

/** 差分の上に浮かせる操作。入力欄を開いている間は、書いている行が外れたり隠れたりしないように見せない */
@Composable
private fun BoxScope.FloatingActions(
    state: DiffUiState,
    talks: TalkUiState,
    find: FindControl?,
    listState: DiffListState,
    onPerform: (DiffAction) -> Unit,
    onReload: () -> Unit,
    onOpenPanel: (DiffPanel) -> Unit,
    onOpenReview: (commit: String) -> Unit,
) {
    // 選んだコミットの変更は、push があっても変わらない
    if (state.subject is DiffSubject.Pull && state.isOlderThan(talks.headCommit) && !state.progress.isLoading) {
        NewCommitButton(onReload, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
    }
    if (find != null && state.found.isOpen) {
        FindMover(find)
        return
    }
    val onHideWhitespace = { isHidden: Boolean -> onPerform(DiffAction.HideWhitespace(isHidden)) }
    if (!state.canComment) {
        CommitToolbar(
            state,
            listState,
            onOpenFiles = { onOpenPanel(DiffPanel.Files) },
            onHideWhitespace,
            Modifier.align(Alignment.BottomEnd),
        )
        return
    }
    DiffToolbar(
        state,
        talks.unresolved?.size,
        listState,
        onOpenPanel,
        onOpenReview = { onOpenReview(state.headCommit) },
        onShowTalks = { onPerform(DiffAction.ShowTalks(it)) },
        onHideWhitespace,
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
