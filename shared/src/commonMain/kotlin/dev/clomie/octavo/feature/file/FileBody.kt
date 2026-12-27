package dev.clomie.octavo.feature.file

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import dev.clomie.octavo.core.code.CodeLayout
import dev.clomie.octavo.core.code.CodeSelectionArea
import dev.clomie.octavo.core.code.NumberedLine
import dev.clomie.octavo.core.code.hasSelectedText
import dev.clomie.octavo.core.code.pinchToResize
import dev.clomie.octavo.core.code.rememberCodeMetrics
import dev.clomie.octavo.core.design.BrowserNotice
import dev.clomie.octavo.core.design.HorizontalOffset
import dev.clomie.octavo.core.design.LoadedImage
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ZoomBox
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.find.Highlight
import dev.clomie.octavo.core.find.ListItem
import dev.clomie.octavo.core.find.ShowFound
import dev.clomie.octavo.core.find.rememberFindScroll
import dev.clomie.octavo.core.listing.ShownEffect
import dev.clomie.octavo.core.markdown.FullImage
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.rememberImageRequest
import dev.clomie.octavo.core.settings.LineDisplay
import kotlinx.coroutines.flow.first
import kotlin.time.Instant

/** ファイルの中身 */
@Composable
internal fun FileBody(
    state: FileUiState,
    /** 整えた文書の中の検索。文書を見せていなければ null */
    search: MarkdownSearch?,
    onPerform: (FileAction) -> Unit,
    onOpenInBrowser: () -> Unit,
    onCopy: (String) -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    now: Instant,
) {
    // 整えた文書を見て戻ったときに、見ていた行を保つ
    val lines = rememberLazyListState()
    val file = state.file ?: return
    when {
        state.view == FileView.Preview && file.imageUrl != null -> {
            FileImage(file.imageUrl, file.place.name, onOpenInBrowser)
        }

        state.view == FileView.Preview -> {
            val document = state.shownDocument
            if (document != null && search != null) {
                val bottom = if (search.isOpen) FindMoverSpace else 0.dp
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
                    item {
                        val inset = Modifier.padding(horizontal = ScreenEdge, vertical = 12.dp)
                        MarkdownView(document.blocks, search.actions, inset)
                    }
                }
            }
        }

        file.code != null -> {
            CodeLines(state, file.code, lines, onPerform, onCopy, onOpenCommit, now)
        }

        else -> {
            BrowserNotice("Can't show this file here (${fileSizeText(file.bytes)})", onOpenInBrowser)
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
    onOpenCommit: (sha: String) -> Unit,
    now: Instant,
) {
    val blame = state.blame?.takeIf { state.view == FileView.Blame }
    val metrics = rememberCodeMetrics(state.display.codeSize)
    val textSelection = remember { SelectionState() }
    val sideways = remember { HorizontalOffset() }
    ShownEffect(lines) { keys -> onPerform(FileAction.ShowLines(keys.map { it.toInt() + 1 })) }
    ShowTarget(state.target, lines, onShow = { onPerform(FileAction.TargetShown) })
    KeepInView(state.usages?.number, lines)
    val scroll = rememberFindScroll()
    ShowFound(state.found, scroll, lines) { state.found.shown?.let { ListItem(it.place - 1, it.place - 1) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val offset = sideways.takeIf { state.display.fileDisplay == LineDisplay.Scroll }
        val layout =
            CodeLayout(metrics, code.lines.size, code.maxColumns, maxWidth, offset, scroll) {
                textSelection.hasSelectedText
            }
        CodeSelectionArea(textSelection, onCopy, Modifier.fillMaxSize()) {
            LazyColumn(
                state = lines,
                // 最後の行が、右下のボタンに隠れないようにする
                contentPadding =
                    PaddingValues(
                        top = if (blame == null) 4.dp else 0.dp,
                        bottom = if (state.found.isOpen) FindMoverSpace else 24.dp,
                    ),
                modifier =
                    Modifier
                        .fillMaxSize()
                        .pinchToResize(state.display.codeSize) { onPerform(FileAction.SetCodeSize(it)) },
            ) {
                items(code.lines.size, key = { it }, contentType = { "line" }) { index ->
                    val number = index + 1
                    Column {
                        blame?.startingAt(number)?.let { RangeHeading(state, it, onPerform, onOpenCommit, now) }
                        NumberedLine(
                            // 差分と同じく、番号とコードの間を 1 文字空ける
                            "$number ",
                            rememberLineText(state, code, number, layout.columns),
                            layout,
                            isSelected = state.selection?.contains(number) == true,
                            onClick = { onPerform(FileAction.SelectLine(number)) },
                            Modifier.ageBar(blame?.at(number)),
                            // 行を選んでいる間は、どこを押しても、選ぶ範囲を広げる
                            onClickName =
                                { name: String -> onPerform(FileAction.FindUsages(name, number)) }
                                    .takeIf { code.hasDefinitions && state.selection == null },
                        )
                    }
                }
            }
        }
        if (blame != null) PinnedBlameHeading(blame, lines) { RangeHeading(state, it, onPerform, onOpenCommit, now) }
    }
}

/** [number] 行目に、押した名前と、探している言葉の色を付ける */
@Composable
private fun rememberLineText(
    state: FileUiState,
    code: SourceCode,
    number: Int,
    columns: Int?,
): AnnotatedString {
    val colors = OctavoTheme.colors
    val line = code.lines[number - 1]
    val marks = state.found.marksAt(number)
    val spot = state.spot?.takeIf { it.number == number }
    return remember(line, columns, colors, state.name, marks, spot) {
        val names = state.name?.let(line::occurrences).orEmpty()
        line.toAnnotatedString(
            columns,
            colors.syntax,
            (names + listOfNotNull(spot?.range)).map { Highlight(it, colors.nameBackground) } +
                marks?.highlightsIn(line.findableText, colors).orEmpty(),
            marksNames = code.hasDefinitions,
        )
    }
}

@Composable
private fun RangeHeading(
    state: FileUiState,
    range: BlameRange,
    onPerform: (FileAction) -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    now: Instant,
) = BlameHeading(
    range,
    state.commits[range.commitId],
    now,
    onOpenCommit,
    onOpenBefore = { onPerform(FileAction.OpenBefore(range)) },
    Modifier.ageBar(range),
)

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

/** 下から一覧が開いて画面が狭くなっても、押した [number] 行目を見えるままにする */
@Composable
private fun KeepInView(
    number: Int?,
    lines: LazyListState,
) {
    // 別の画面から戻ったときに、送った位置を変えないように、もう見せた行を覚えておく
    var kept by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(number) {
        if (number != null && number != kept) {
            // 一覧を開いた後の高さで測る
            withFrameNanos {}
            val layout = lines.layoutInfo
            val shown = layout.visibleItemsInfo.find { it.index == number - 1 }
            val isHidden = shown == null || shown.offset + shown.size > layout.viewportEndOffset
            if (isHidden) lines.scrollToItem(number - 1, -layout.viewportSize.height / 2)
        }
        kept = number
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
        BrowserNotice("Can't load the image", onOpenInBrowser)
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
