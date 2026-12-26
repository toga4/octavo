package dev.clomie.octavo.feature.file

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import dev.clomie.octavo.core.code.CodeLayout
import dev.clomie.octavo.core.code.CodeSelectionArea
import dev.clomie.octavo.core.code.NumberedLine
import dev.clomie.octavo.core.code.hasSelectedText
import dev.clomie.octavo.core.code.pinchToResize
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.HorizontalOffset
import dev.clomie.octavo.core.design.LoadedImage
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.ZoomBox
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.markdown.FullImage
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.rememberImageRequest
import dev.clomie.octavo.core.settings.LineDisplay
import kotlinx.coroutines.flow.first

/** ファイルの中身 */
@Composable
internal fun FileBody(
    state: FileUiState,
    onPerform: (FileAction) -> Unit,
    onOpenInBrowser: () -> Unit,
    onCopy: (String) -> Unit,
    actions: MarkdownActions,
) {
    // 整えた文書を見て戻ったときに、見ていた行を保つ
    val lines = rememberLazyListState()
    val file = state.file ?: return
    when {
        state.view == FileView.Preview && file.imageUrl != null -> {
            FileImage(file.imageUrl, file.place.name, onOpenInBrowser)
        }

        state.view == FileView.Preview -> {
            state.document?.let {
                LazyColumn(Modifier.fillMaxSize()) {
                    item { MarkdownView(it.blocks, actions, Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) }
                }
            }
        }

        file.code != null -> {
            CodeLines(state, file.code, lines, onPerform, onCopy)
        }

        else -> {
            Unreadable("アプリでは見られないファイル (${fileSizeText(file.bytes)})", onOpenInBrowser)
        }
    }
}

@Composable
private fun CodeLines(
    state: FileUiState,
    code: SourceCode,
    lines: LazyListState,
    onPerform: (FileAction) -> Unit,
    onCopy: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    val metrics = rememberCodeMetrics(state.display.codeSize)
    val textSelection = remember { SelectionState() }
    val sideways = remember { HorizontalOffset() }
    ShowTarget(state.target, lines, onShow = { onPerform(FileAction.TargetShown) })
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val offset = sideways.takeIf { state.display.fileDisplay == LineDisplay.Scroll }
        val layout =
            CodeLayout.of(metrics, code.lines.size, code.maxColumns, maxWidth, offset) { textSelection.hasSelectedText }
        CodeSelectionArea(textSelection, onCopy, Modifier.fillMaxSize()) {
            LazyColumn(
                state = lines,
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .pinchToResize(state.display.codeSize) { onPerform(FileAction.SetCodeSize(it)) },
            ) {
                items(code.lines.size, key = { it }, contentType = { "line" }) { index ->
                    val line = code.lines[index]
                    val number = index + 1
                    val text = remember(line, layout.columns, colors) { line.toAnnotatedString(layout.columns, colors) }
                    NumberedLine(
                        // 差分と同じく、番号とコードの間を 1 文字空ける
                        "$number ",
                        text,
                        layout,
                        isSelected = state.selection?.contains(number) == true,
                        onClick = { onPerform(FileAction.SelectLine(number)) },
                    )
                }
            }
        }
    }
}

/** [target] 行目を、画面の上から 3 分の 1 に見せる */
@Composable
private fun ShowTarget(
    target: Int?,
    lines: LazyListState,
    onShow: () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        // 画面を作り直した直後は、まだ高さが決まっていない
        val height = snapshotFlow { lines.layoutInfo.viewportSize.height }.first { it > 0 }
        lines.scrollToItem(target - 1, -height / 3)
        currentOnShow()
    }
}

@Composable
private fun FileImage(
    url: String,
    name: String,
    onOpenInBrowser: () -> Unit,
) {
    var isFailed by remember(url) { mutableStateOf(false) }
    if (isFailed) {
        Unreadable("画像を読めない", onOpenInBrowser)
        return
    }
    ZoomBox(Modifier.fillMaxSize()) {
        LoadedImage(
            model = rememberImageRequest(url, FullImage),
            contentDescription = name,
            onState = { state -> isFailed = state is AsyncImagePainter.State.Error },
            modifier = Modifier.fillMaxSize().padding(12.dp),
        )
    }
}

/** 中身の代わりに見せる、見られない理由 */
@Composable
private fun Unreadable(
    reason: String,
    onOpenInBrowser: () -> Unit,
) = Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(reason, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    GlyphButton(Glyph.External, "ブラウザで見る", onOpenInBrowser)
}
