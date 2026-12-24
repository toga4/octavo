package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    val sections = remember(state.files, state.openKinds) { state.sections() }
    ShowTarget(state.target, sections, listState.lazy, onShow = { onPerform(DiffAction.TargetShown) })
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
                            state = section.state,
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

/** [target] のファイルの見出しへ移る */
@Composable
private fun ShowTarget(
    target: String?,
    sections: List<DiffSection>,
    lazy: LazyListState,
    onShow: () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(target, sections) {
        if (target == null) return@LaunchedEffect
        sections.findFile(target)?.let { lazy.requestScrollToItem(sections.indexOfHeader(it)) }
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
    state: DiffFileState,
    layout: FileLayout,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    if (!state.isOpen) return
    val path = state.file.path
    if (state.file.hunks == null) {
        item(key = "none:$path", contentType = "none") {
            BrowserRow("大きいファイルかバイナリ", onOpenInBrowser)
        }
        return
    }
    items(state.content.rows, key = { "$path:${it.key}" }, contentType = { it::class }) { row ->
        when (row) {
            is DiffRow.Line -> {
                CodeLine(row, layout)
            }

            is DiffRow.Gap -> {
                GapLine(row, state.loadingGap == row.index, layout, { onPerform(DiffAction.Reveal(path, row)) })
            }
        }
    }
}
