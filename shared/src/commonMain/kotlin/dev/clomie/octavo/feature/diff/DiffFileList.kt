package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.anchor.markLinkedLine
import dev.clomie.octavo.core.code.CodeLayout
import dev.clomie.octavo.core.code.CodeMetrics
import dev.clomie.octavo.core.code.CodeSelectionArea
import dev.clomie.octavo.core.code.PlacedName
import dev.clomie.octavo.core.code.hasSelectedText
import dev.clomie.octavo.core.code.pinchToResize
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.KeepItemVisible
import dev.clomie.octavo.core.design.showInUpperThird
import dev.clomie.octavo.core.design.showWholeItem
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.find.ShowFound
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.isTargetOf
import dev.clomie.octavo.core.text.countText

@Composable
internal fun FileList(
    state: DiffUiState,
    /** PR のすべての会話。まだ読んでいなければ null */
    talks: List<Talk>?,
    /** 開いている入力欄の送り先。行を選んで書く、自分のコメントの欄を除く */
    writingTo: Recipient?,
    listState: DiffListState,
    textSelection: SelectionState,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    /** 選んだ名前の定義と参照元を見せる */
    onFindReferences: (PlacedName) -> Unit,
    markdownActions: MarkdownActions,
    talkSlot: TalkSlot,
    heading: @Composable () -> Unit = {},
) {
    val codeSize = state.display.codeSize
    val metrics = rememberCodeMetrics(codeSize)
    val sections = rememberSections(state, talks)
    ShowTarget(state.target, sections, listState.lazy, onShow = { onPerform(DiffAction.TargetShown) })
    ShowFound(state.found, listState.findScroll, listState.lazy) {
        state.found.shown?.let { sections.itemOf(it.place) }
    }
    if (state.found.isOpen) ReportTop(sections, listState.lazy, onShow = { onPerform(DiffAction.ShowTop(it)) })
    KeepSelectionVisible(state.selection, sections, listState)
    KeepItemVisible(listState.lazy, sections.indexOfTalk { it.isTargetOf(writingTo) } ?: -1)
    val handles = rememberRangeHandles(listState, state.selection, sections)
    val canSelect = state.canComment && writingTo == null
    val rowActions = RowActions(canSelect, onPerform, onOpenInBrowser, talkSlot, markdownActions)
    val onMove = { edge: SelectionEdge, row: String -> onPerform(NoteAction.MoveSelection(edge, row)) }
    AutoScrollWhileDragging(handles, onMove)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        CodeSelectionArea(textSelection, onCopy, Modifier.fillMaxSize(), onFindReferences) {
            LazyColumn(
                state = listState.lazy,
                contentPadding = listPadding(),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .dragRangeHandles(handles, onMove)
                        .pinchToResize(codeSize) { onPerform(DiffAction.SetCodeSize(it)) },
            ) {
                for (section in sections) {
                    val onFold = { action: DiffAction ->
                        listState.keepHeader(section, sections)
                        onPerform(action)
                    }
                    when (section) {
                        is DiffSection.Heading -> {
                            item(key = "heading", contentType = "heading") { DisableSelection { heading() } }
                        }

                        is DiffSection.Kind -> {
                            kindHeader(section, onFold)
                        }

                        is DiffSection.File -> {
                            fileHeader(section, state.canMark, onFold)
                            fileContent(
                                section = section,
                                state = state,
                                layout = section.state.layout(metrics, width, listState, textSelection),
                                actions = rowActions,
                            )
                        }
                    }
                }
                endOfFiles(state, onOpenInBrowser)
            }
        }
        RangeHandleMarks(handles, onStep = { edge, step -> stepSelection(state, edge, step, onMove) })
    }
}

@Composable
private fun rememberSections(
    state: DiffUiState,
    talks: List<Talk>?,
): List<DiffSection> {
    val showsTalks = state.display.showsTalks
    return remember(
        state.headCommit,
        state.files,
        state.openKinds,
        state.notes,
        state.isMine,
        state.isAtHead,
        talks,
        showsTalks,
    ) {
        state.sections(talks)
    }
}

/** 並べるファイルが無いときと、並べきれないときの行 */
private fun LazyListScope.endOfFiles(
    state: DiffUiState,
    onOpenInBrowser: (String) -> Unit,
) {
    // マージのコミットは、ファイルを変えていないことがある
    if (state.headCommit.isNotEmpty() && state.files.isEmpty()) {
        item(key = "empty", contentType = "empty") { EmptyRow() }
    }
    val rest =
        when {
            state.isCut -> "More files"
            state.omittedFiles > 0 -> countText(state.omittedFiles, "more file")
            else -> return
        }
    item(key = "omitted", contentType = "omitted") {
        DisableSelection { BrowserRow(rest) { onOpenInBrowser(state.subject.url) } }
    }
}

/** 種類の見出し。選べる文字ではない */
private fun LazyListScope.kindHeader(
    section: DiffSection.Kind,
    onFold: (DiffAction) -> Unit,
) {
    stickyHeader(key = "kind:${section.kind}", contentType = "kind") {
        DisableSelection { KindRow(section, onClick = { onFold(DiffAction.ToggleKind(section.kind)) }) }
    }
}

/** ファイルの見出し。選べる文字ではない */
private fun LazyListScope.fileHeader(
    section: DiffSection.File,
    canMark: Boolean,
    onFold: (DiffAction) -> Unit,
) {
    val path = section.state.file.path
    stickyHeader(key = "file:$path", contentType = "file") {
        DisableSelection {
            FileHeader(
                state = section.state,
                unresolvedCount = section.unresolvedCount,
                onClick = { onFold(DiffAction.ToggleFile(path)) },
                onToggleView = if (canMark) ({ onFold(DiffAction.ToggleViewed(path)) }) else null,
            )
        }
    }
}

/** 選んだ範囲の [edge] を [step] 行動かす。動かせたら true を返す */
private fun stepSelection(
    state: DiffUiState,
    edge: SelectionEdge,
    step: Int,
    onMove: (SelectionEdge, String) -> Unit,
): Boolean {
    val selection = state.selection ?: return false
    val file = state.find(selection.path) ?: return false
    val to = file.rowBeside(selection, edge, step)?.key ?: return false
    if (file.move(selection, edge, to) == null) return false
    onMove(edge, to)
    return true
}

/** [target] の行へ移る。行が差分に無ければ、ファイルの見出しへ移る */
@Composable
private fun ShowTarget(
    target: DiffPosition?,
    sections: List<DiffSection>,
    lazy: LazyListState,
    onShow: () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(target, sections) {
        if (target == null) return@LaunchedEffect
        sections.findFile(target.path)?.let { section ->
            val header = sections.indexOfHeader(section)
            when (val line = target.line?.let { section.offsetOfLine(target) }) {
                null -> lazy.requestScrollToItem(header)
                else -> lazy.showInUpperThird(header + line)
            }
        }
        currentOnShow()
    }
}

private fun DiffFileState.layout(
    metrics: CodeMetrics,
    width: Dp,
    listState: DiffListState,
    textSelection: SelectionState,
): FileLayout {
    val offset = if (listState.lineDisplay == LineDisplay.Wrap) null else listState.offsetOf(file.path)
    val code =
        CodeLayout(metrics, content.maxNumber, content.maxColumns, width, offset, listState.findScroll) {
            textSelection.hasSelectedText
        }
    return FileLayout(file.path, code, listState::measuredLine)
}

@Composable
private fun listPadding(): PaddingValues {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    // 右下の操作に、最後の行が隠れないようにする
    return PaddingValues(bottom = bottom.calculateBottomPadding() + 64.dp)
}

private fun LazyListScope.fileContent(
    section: DiffSection.File,
    state: DiffUiState,
    layout: FileLayout,
    actions: RowActions,
) {
    if (!section.isOpen) return
    val file = section.state
    val path = file.file.path
    if (section.hasDetached) {
        item(key = "detached:$path", contentType = "detached") {
            DisableSelection {
                Column {
                    Comments(section.talks.detached, section.notes.detached, layout, showsCode = true, actions)
                }
            }
        }
    }
    if (file.file.hunks == null) {
        item(key = "none:$path", contentType = "none") {
            DisableSelection { FileWithoutLines(state, file.file, actions) }
        }
        return
    }
    val rows = file.content.rows
    val selected = file.indicesOf(state.selection) ?: IntRange.EMPTY
    val linked = file.indicesOf(state.linked) ?: IntRange.EMPTY
    items(rows.size, key = { rowItemKey(path, rows[it].key) }, contentType = { rows[it]::class }) { index ->
        when (val row = rows[index]) {
            is DiffRow.Line -> {
                Column {
                    // 範囲の最後の行の下にコメントが付いても、つまみは行の下の端に置く
                    val measure =
                        if (index == selected.last) {
                            Modifier.onSizeChanged { layout.onMeasured(row.key, it.height) }
                        } else {
                            Modifier
                        }
                    val onSelect = { actions.onPerform(NoteAction.SelectLine(path, row)) }
                    CodeLine(
                        row,
                        layout,
                        state.found.marksAt(RowPlace(path, row.key)),
                        index in selected,
                        onSelect.takeIf { actions.canSelect && state.canCommentOn(row.side) },
                        measure.markLinkedLine(index in linked),
                    )
                    DisableSelection { CommentsBelow(section, row, layout, actions) }
                }
            }

            is DiffRow.Gap -> {
                DisableSelection {
                    Column {
                        GapLine(
                            row,
                            file.loadingGap == row.index,
                            layout,
                            { actions.onPerform(DiffAction.Reveal(path, row)) },
                        )
                        CommentsBelow(section, row, layout, actions)
                    }
                }
            }
        }
    }
}

/** 入力欄やキーボードで一覧が短くなっても、選んだ行が隠れないように送る。行の下の会話は、長いことがあるため数えない */
@Composable
private fun KeepSelectionVisible(
    selection: LineSelection?,
    sections: List<DiffSection>,
    listState: DiffListState,
) {
    val lazy = listState.lazy
    // 省いた行を開くと選んだ行の位置が変わるため、一覧の高さが変わるたびに、そのときの並びで位置を求める
    val currentSections by rememberUpdatedState(sections)
    LaunchedEffect(selection, lazy) {
        if (selection == null) return@LaunchedEffect
        snapshotFlow { lazy.layoutInfo.viewportSize.height to listState.lineHeightOf(selection.last) }.collect {
            // つまみを引いている間は、指の下の行を見ているため、範囲の端の行へ戻さない
            if (listState.drag.edge != null) return@collect

            val section = currentSections.findFile(selection.path) ?: return@collect
            val offset = section.offsetOfRow(selection.last) ?: return@collect
            lazy.showWholeItem(currentSections.indexOfHeader(section) + offset, height = it.second ?: 0)
        }
    }
}
