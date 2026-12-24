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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.settings.LineDisplay

@Composable
internal fun FileList(
    state: DiffUiState,
    lineDisplay: LineDisplay,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    val codeSize = state.display.codeSize
    val metrics = rememberCodeMetrics(codeSize)
    val offsets = remember { mutableMapOf<String, HorizontalOffset>() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        LazyColumn(
            state = rememberLazyListState(),
            contentPadding = listPadding(),
            modifier = Modifier.fillMaxSize().pinchToResize(codeSize) { onPerform(DiffAction.SetCodeSize(it)) },
        ) {
            for (kind in FileKind.entries) {
                val files = state.files.filter { it.file.kind == kind }
                if (files.isEmpty()) continue
                // 種類が 1 つだけなら、分ける見出しは要らない
                if (files.size < state.files.size && kind != FileKind.Source) {
                    stickyHeader(key = "kind:$kind", contentType = "kind") {
                        KindRow(
                            kind = kind,
                            files = files,
                            isOpen = kind in state.openKinds,
                            onClick = { onPerform(DiffAction.ToggleKind(kind)) },
                        )
                    }
                }
                if (kind in state.openKinds) {
                    files.forEach { file ->
                        val gutterWidth = metrics.gutterWidth(file.content.maxNumber)
                        val isWrapped = lineDisplay == LineDisplay.Wrap
                        val layout =
                            FileLayout(
                                metrics = metrics,
                                gutterWidth = gutterWidth,
                                contentWidth = (file.content.maxColumns + 1) * metrics.charWidth,
                                columns = if (isWrapped) metrics.columnsIn(width - gutterWidth - 4.dp) else null,
                                offset = if (isWrapped) null else offsets.getOrPut(file.file.path, ::HorizontalOffset),
                            )
                        file(
                            state = file,
                            layout = layout,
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

@Composable
private fun listPadding(): PaddingValues {
    val bottom = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    // 右下の操作に、最後の行が隠れないようにする
    return PaddingValues(bottom = bottom.calculateBottomPadding() + 64.dp)
}

private fun LazyListScope.file(
    state: DiffFileState,
    layout: FileLayout,
    onPerform: (DiffAction) -> Unit,
    onOpenInBrowser: () -> Unit,
) {
    val path = state.file.path
    stickyHeader(key = "file:$path", contentType = "file") {
        FileHeader(state, onClick = { onPerform(DiffAction.ToggleFile(path)) })
    }
    if (!state.isOpen) return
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
