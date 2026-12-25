package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.github.shortCommit

@Composable
fun DiffRoute(
    viewModel: DiffViewModel,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 画面に戻ったときに読み直さない。読み直すと、読んでいる位置と開いた行が消える
    val state by viewModel.state.collectAsStateWithLifecycle()
    DiffScreen(
        state,
        viewModel::perform,
        onBack,
        onOpenReview,
        onOpenRecheck,
        onOpenInBrowser,
        onCopy,
        modifier,
    )
}

@Composable
fun DiffScreen(
    state: DiffUiState,
    onPerform: (DiffAction) -> Unit,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var panel by rememberSaveable { mutableStateOf<DiffPanel?>(null) }
    // 一覧やコメントを開いて戻ったときに、見ていた位置を保つ
    val listState = rememberDiffListState(state.display.lineDisplay)
    val treeState = rememberFileTreeState()
    // 選ぶ行を変えても、書きかけの文を残す
    val draft = rememberTextFieldState()
    // コメントを保存できてから、書きかけの文を空にする
    val currentOnPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(state.isNoteSaved) {
        if (!state.isNoteSaved) return@LaunchedEffect
        draft.clearText()
        currentOnPerform(NoteAction.DraftCleared)
    }
    // パネルは画面の遷移と同じ動きで開閉し、「戻る」の操作でも閉じる
    val layers = remember(panel) { listOfNotNull(DiffLayer.Lines, panel?.let(DiffLayer::Panel)) }
    ScreenNavDisplay(layers, onBack = { panel = null }, modifier) { layer ->
        when (layer) {
            DiffLayer.Lines -> {
                DiffBody(
                    state,
                    listState,
                    draft,
                    onPerform,
                    onBack,
                    onOpenReview,
                    onOpenRecheck,
                    onOpenInBrowser,
                    onCopy,
                    onOpenPanel = { panel = it },
                )
            }

            is DiffLayer.Panel -> {
                when (layer.panel) {
                    DiffPanel.Files -> {
                        DiffFilesPanel(
                            state = state,
                            treeState = treeState,
                            onSelect = {
                                onPerform(DiffAction.Show(DiffPosition(it)))
                                panel = null
                            },
                            onToggleView = { onPerform(DiffAction.ToggleViewed(it)) },
                            onClose = { panel = null },
                        )
                    }

                    DiffPanel.Notes -> {
                        NotesPanel(
                            state.ref.number,
                            state.orderedNotes,
                            state.failures,
                            onPerform,
                            onCopy,
                            onClose = { panel = null },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffBody(
    state: DiffUiState,
    listState: DiffListState,
    draft: TextFieldState,
    onPerform: (DiffAction) -> Unit,
    onBack: () -> Unit,
    onOpenReview: (commit: String) -> Unit,
    onOpenRecheck: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenPanel: (DiffPanel) -> Unit,
) {
    val anchor = state.selectionAnchor
    // 一覧に戻るたびに、新しい選択を始める。選んだ文字は、入力欄へ入れるために、一覧と入力欄が共有する
    val textSelection = remember { SelectionState() }
    val editorSize = if (anchor == null) null else rememberEditorSize()
    // 入力欄を広げている間は、差分を隠す。見ていた位置は listState に残る
    val showsDiff = editorSize?.isExpanded != true
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsDiff) {
            TitleBar(state, onBack, onOpenRecheck)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        state.progress.error?.let { ErrorRow(it, onRetry = { onPerform(DiffAction.Load) }) }
        if (showsDiff) {
            Box(Modifier.weight(1f)) {
                FileList(state, listState, textSelection, onPerform, onOpenInBrowser, onCopy)
                if (state.progress.isLoading) LoadingIcon(Modifier.align(Alignment.Center))
                if (anchor == null) {
                    DiffToolbar(
                        state,
                        listState,
                        onOpenPanel,
                        onOpenReview = { onOpenReview(state.headCommit) },
                        Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }
        if (anchor != null && editorSize != null) {
            NoteEditor(
                state.selection?.path.orEmpty(),
                anchor,
                draft,
                editorSize,
                state.isSavingNote,
                state.people.takeIf { state.isMine == false },
                textSelection,
                rememberCodeMetrics(state.display.codeSize).style,
                onPerform,
            )
        }
    }
}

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
private fun LoadingIcon(modifier: Modifier = Modifier) {
    GlyphIcon(Glyph.Running, "読み込み中", modifier, size = 24.dp, tint = OctavoTheme.colors.subtle)
}

@Composable
private fun TitleBar(
    state: DiffUiState,
    onBack: () -> Unit,
    onOpenRecheck: () -> Unit,
) {
    // ほかの人の PR へのコメントは、会話の画面で追える
    val canRecheck = state.isMine == true
    Row(Modifier.padding(end = if (canRecheck) 2.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)) {
                    append(state.commit?.let { "${it.shortCommit()} " } ?: "#${state.ref.number} ")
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
