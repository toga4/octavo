package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.settings.LineDisplay

@Composable
internal fun FileList(
    state: DiffUiState,
    listState: DiffListState,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    val codeSize = state.display.codeSize
    val metrics = rememberCodeMetrics(codeSize)
    val sections = remember(state.files, state.openKinds, state.notes) { state.sections() }
    ShowTarget(state.target, sections, listState.lazy, onShow = { onPerform(DiffAction.TargetShown) })
    KeepSelectionVisible(state.selection, sections, listState.lazy)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        LazyColumn(
            state = listState.lazy,
            contentPadding = listPadding(),
            modifier = Modifier.fillMaxSize().pinchToResize(codeSize) { onPerform(DiffAction.SetCodeSize(it)) },
        ) {
            for (section in sections) {
                val onFold = { action: DiffAction ->
                    listState.keepHeader(section, sections)
                    onPerform(action)
                }
                when (section) {
                    is DiffSection.Kind -> {
                        stickyHeader(key = "kind:${section.kind}", contentType = "kind") {
                            KindRow(section, onClick = { onFold(DiffAction.ToggleKind(section.kind)) })
                        }
                    }

                    is DiffSection.File -> {
                        val path = section.state.file.path
                        stickyHeader(key = "file:$path", contentType = "file") {
                            FileHeader(
                                state = section.state,
                                onClick = { onFold(DiffAction.ToggleFile(path)) },
                                onToggleView = { onFold(DiffAction.ToggleViewed(path)) },
                            )
                        }
                        fileContent(
                            section = section,
                            selection = state.selection,
                            layout = section.state.layout(metrics, width, listState),
                            onPerform = onPerform,
                            onOpenInBrowser = { onOpenInBrowser("${state.ref.url}/files") },
                        )
                    }
                }
            }
            if (state.omittedFiles > 0) {
                item(key = "omitted", contentType = "omitted") {
                    BrowserRow("ほか ${state.omittedFiles} ファイル") { onOpenInBrowser("${state.ref.url}/files") }
                }
            }
        }
    }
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

                // 前の行も見えるように、画面の上から 3 分の 1 に置く
                else -> lazy.requestScrollToItem(header + line, -lazy.layoutInfo.viewportSize.height / 3)
            }
        }
        currentOnShow()
    }
}

private fun DiffFileState.layout(
    metrics: CodeMetrics,
    width: Dp,
    listState: DiffListState,
): FileLayout {
    val gutterWidth = metrics.gutterWidth(content.maxNumber)
    val isWrapped = listState.lineDisplay == LineDisplay.Wrap
    return FileLayout(
        metrics = metrics,
        gutterWidth = gutterWidth,
        contentWidth = (content.maxColumns + 1) * metrics.charWidth,
        columns = if (isWrapped) metrics.columnsIn(width - gutterWidth - 4.dp) else null,
        offset = if (isWrapped) null else listState.offsetOf(file.path),
    )
}

@Composable
private fun listPadding(): PaddingValues {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    // 右下の操作に、最後の行が隠れないようにする
    return PaddingValues(bottom = bottom.calculateBottomPadding() + 64.dp)
}

private fun LazyListScope.fileContent(
    section: DiffSection.File,
    selection: LineSelection?,
    layout: FileLayout,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    if (!section.isOpen) return
    val state = section.state
    val path = state.file.path
    if (section.notes.detached.isNotEmpty()) {
        item(key = "detached:$path", contentType = "detached") {
            DetachedNotes(section.notes.detached, layout, onRemove = { onPerform(NoteAction.Remove(it)) })
        }
    }
    if (state.file.hunks == null) {
        item(key = "none:$path", contentType = "none") {
            BrowserRow("大きいファイルかバイナリ", onOpenInBrowser)
        }
        return
    }
    val rows = state.content.rows
    val selected = selection?.takeIf { it.path == path }?.let(state.content::indicesOf) ?: IntRange.EMPTY
    items(rows.size, key = { "$path:${rows[it].key}" }, contentType = { rows[it]::class }) { index ->
        when (val row = rows[index]) {
            is DiffRow.Line -> {
                Column {
                    CodeLine(row, layout, index in selected, { onPerform(NoteAction.SelectLine(path, row)) })
                    section.notes.byRow[row.key]?.forEach { note ->
                        NoteBubble(note, { onPerform(NoteAction.Remove(note.id)) }, Modifier.besideGutter(layout))
                    }
                }
            }

            is DiffRow.Gap -> {
                Column {
                    GapLine(row, state.loadingGap == row.index, layout, { onPerform(DiffAction.Reveal(path, row)) })
                    section.notes.byRow[row.key]?.forEach { note ->
                        NoteWithCode(note, layout, onRemove = { onPerform(NoteAction.Remove(note.id)) })
                    }
                }
            }
        }
    }
}

/** 入力欄やキーボードで一覧が短くなっても、選んだ行が隠れないように送る */
@Composable
private fun KeepSelectionVisible(
    selection: LineSelection?,
    sections: List<DiffSection>,
    lazy: LazyListState,
) {
    // 省いた行を開くと選んだ行の位置が変わるため、一覧の高さが変わるたびに、そのときの並びで位置を求める
    val currentSections by rememberUpdatedState(sections)
    LaunchedEffect(selection, lazy) {
        if (selection == null) return@LaunchedEffect
        snapshotFlow { lazy.layoutInfo.viewportSize.height }.collect {
            val section = currentSections.findFile(selection.path) ?: return@collect
            val offset = section.offsetOfRow(selection.last) ?: return@collect
            lazy.showWholeItem(currentSections.indexOfHeader(section) + offset)
        }
    }
}

/** [index] の項目の下の端が隠れていたら、見えるまで送る */
private suspend fun LazyListState.showWholeItem(index: Int) {
    if (layoutInfo.visibleItemsInfo.isEmpty()) return
    val item = layoutInfo.visibleItemsInfo.find { it.index == index }
    val bottom = layoutInfo.viewportEndOffset
    when {
        item != null -> scrollBy((item.offset + item.size - bottom).coerceAtLeast(0).toFloat())
        index > firstVisibleItemIndex -> scrollToItem(index, -bottom / 2)
    }
}
