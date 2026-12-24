package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay

/** 差分の画面でできる操作 */
interface DiffActions {
    fun back()

    fun retry()

    fun toggleKind(kind: FileKind)

    fun toggleFile(path: String)

    fun toggleViewed(path: String)

    /** [path] のファイルの場所へ移る */
    fun show(path: String)

    fun onTargetShown()

    fun reveal(
        path: String,
        gap: DiffRow.Gap,
    )

    fun selectLine(
        path: String,
        row: DiffRow.Line,
    )

    fun moveSelection(
        edge: SelectionEdge,
        step: Int,
    )

    fun clearSelection()

    fun addNote(text: String)

    /** コメントをまとめてコピーする */
    fun copyNotes(notes: List<Note>)

    fun removeNote(id: Int)

    fun setCodeSize(size: Int)

    fun openInBrowser(url: String)
}

@Composable
fun DiffRoute(
    viewModel: DiffViewModel,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.displaySettings.collectAsStateWithLifecycle()
    val actions =
        remember(viewModel, onBack, onOpenInBrowser, onCopy) {
            object : DiffActions {
                override fun back() = onBack()

                override fun retry() = viewModel.load()

                override fun toggleKind(kind: FileKind) = viewModel.toggleKind(kind)

                override fun toggleFile(path: String) = viewModel.toggleFile(path)

                override fun toggleViewed(path: String) = viewModel.toggleViewed(path)

                override fun show(path: String) = viewModel.show(path)

                override fun onTargetShown() = viewModel.onTargetShown()

                override fun reveal(
                    path: String,
                    gap: DiffRow.Gap,
                ) = viewModel.reveal(path, gap)

                override fun selectLine(
                    path: String,
                    row: DiffRow.Line,
                ) = viewModel.selectLine(path, row)

                override fun moveSelection(
                    edge: SelectionEdge,
                    step: Int,
                ) = viewModel.moveSelection(edge, step)

                override fun clearSelection() = viewModel.clearSelection()

                override fun addNote(text: String) = viewModel.addNote(text)

                override fun copyNotes(notes: List<Note>) {
                    onCopy(notes.toMessage())
                    viewModel.handNotes(notes)
                }

                override fun removeNote(id: Int) = viewModel.removeNote(id)

                override fun setCodeSize(size: Int) = viewModel.setCodeSize(size)

                override fun openInBrowser(url: String) = onOpenInBrowser(url)
            }
        }
    DiffScreen(state, settings, actions, modifier)
}

@Composable
fun DiffScreen(
    state: DiffUiState,
    settings: DisplaySettings,
    actions: DiffActions,
    modifier: Modifier = Modifier,
) {
    var lineDisplay by rememberSaveable { mutableStateOf(settings.lineDisplay) }
    var panel by rememberSaveable { mutableStateOf<DiffPanel?>(null) }
    // 一覧やコメントを開いて戻ったときに、見ていた位置を保つ
    val listState = rememberLazyListState()
    val offsets = remember { HorizontalOffsets() }
    // 選ぶ行を変えても、書きかけの文を残す
    val draft = rememberTextFieldState()
    if (panel != null) {
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { panel = null },
        )
    }
    when (panel) {
        DiffPanel.Files -> {
            DiffFilesPanel(
                state = state,
                onSelect = {
                    actions.show(it)
                    panel = null
                },
                onToggleView = actions::toggleViewed,
                onClose = { panel = null },
                modifier = modifier,
            )
        }

        DiffPanel.Notes -> {
            NotesPanel(
                number = state.ref.number,
                notes = state.orderedNotes,
                onCopy = actions::copyNotes,
                onRemove = actions::removeNote,
                onClose = { panel = null },
                modifier = modifier,
            )
        }

        null -> {
            DiffBody(
                state = state,
                lineDisplay = lineDisplay,
                onChangeLineDisplay = { lineDisplay = it },
                codeSize = settings.codeSize,
                listState = listState,
                offsets = offsets,
                draft = draft,
                actions = actions,
                onOpenPanel = { panel = it },
                modifier = modifier,
            )
        }
    }
}

/** 差分に重ねて開く画面 */
private enum class DiffPanel { Files, Notes }

@Composable
private fun DiffBody(
    state: DiffUiState,
    lineDisplay: LineDisplay,
    onChangeLineDisplay: (LineDisplay) -> Unit,
    codeSize: Int,
    listState: LazyListState,
    offsets: HorizontalOffsets,
    draft: TextFieldState,
    actions: DiffActions,
    onOpenPanel: (DiffPanel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchor = state.selectionAnchor
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        TitleBar(state, actions::back)
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.error != null) ErrorRow(state.error, actions::retry)
        Box(Modifier.weight(1f)) {
            FileList(state, lineDisplay, codeSize, listState, offsets, actions)
            if (state.isLoading) {
                GlyphIcon(
                    Glyph.Running,
                    "読み込み中",
                    Modifier.align(Alignment.Center),
                    size = 24.dp,
                    tint = OctavoTheme.colors.subtle,
                )
            }
            if (anchor == null) {
                Toolbar(Modifier.align(Alignment.BottomEnd)) {
                    FilesButton(state.progress, onClick = { onOpenPanel(DiffPanel.Files) })
                    LineDisplayButton(lineDisplay, onChangeLineDisplay)
                    NotesButton(state.notes, onClick = { onOpenPanel(DiffPanel.Notes) })
                }
            }
        }
        if (anchor != null) {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = actions::clearSelection,
            )
            NoteEditor(
                anchor = anchor,
                draft = draft,
                onMove = actions::moveSelection,
                onCancel = {
                    draft.clearText()
                    actions.clearSelection()
                },
                onAdd = {
                    actions.addNote(draft.text.toString())
                    draft.clearText()
                },
            )
        }
    }
}

@Composable
private fun TitleBar(
    state: DiffUiState,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "PR の概要に戻る", onBack, glyphSize = 19.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)) {
                    append("#${state.ref.number} ")
                }
                append(state.title)
            },
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FileList(
    state: DiffUiState,
    lineDisplay: LineDisplay,
    codeSize: Int,
    listState: LazyListState,
    offsets: HorizontalOffsets,
    actions: DiffActions,
) {
    val metrics = rememberCodeMetrics(codeSize)
    val sections = remember(state.files, state.openKinds, state.notes) { state.sections() }
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(state.target, sections) {
        val target = state.target ?: return@LaunchedEffect
        sections.indexOfFile(target)?.let { listState.requestScrollToItem(it) }
        currentActions.onTargetShown()
    }

    KeepSelectionVisible(state.selection, sections, listState)

    /** 途中まで見ているまとまりを閉じるときに、後ろのまとまりまで飛ばないように、見出しへ戻す */
    fun keepHeader(index: Int?) {
        if (index != null && listState.firstVisibleItemIndex > index) listState.requestScrollToItem(index)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        LazyColumn(
            state = listState,
            contentPadding = listPadding(),
            modifier = Modifier.fillMaxSize().pinchToResize(codeSize, actions::setCodeSize),
        ) {
            for (section in sections) {
                when (section) {
                    is DiffSection.Kind -> {
                        stickyHeader(key = "kind:${section.kind}", contentType = "kind") {
                            KindRow(section) {
                                if (section.isOpen) keepHeader(sections.indexOfKind(section.kind))
                                actions.toggleKind(section.kind)
                            }
                        }
                    }

                    is DiffSection.File -> {
                        val file = section.state
                        val path = file.file.path
                        val gutterWidth = metrics.gutterWidth(file.content.maxNumber)
                        val isWrapped = lineDisplay == LineDisplay.Wrap
                        val layout =
                            FileLayout(
                                metrics = metrics,
                                gutterWidth = gutterWidth,
                                contentWidth = (file.content.maxColumns + 1) * metrics.charWidth,
                                columns = if (isWrapped) metrics.columnsIn(width - gutterWidth - 4.dp) else null,
                                offset = if (isWrapped) null else offsets.of(path),
                            )
                        stickyHeader(key = "file:$path", contentType = "file") {
                            FileHeader(
                                file,
                                onClick = {
                                    if (file.isOpen) keepHeader(sections.indexOfFile(path))
                                    actions.toggleFile(path)
                                },
                                onToggleView = {
                                    if (file.isOpen) keepHeader(sections.indexOfFile(path))
                                    actions.toggleViewed(path)
                                },
                            )
                        }
                        if (file.isOpen) fileContent(section, layout, state.selection, state.ref, actions)
                    }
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

private fun LazyListScope.fileContent(
    section: DiffSection.File,
    layout: FileLayout,
    selection: LineSelection?,
    ref: PullRequestRef,
    actions: DiffActions,
) {
    val state = section.state
    val path = state.file.path
    if (section.notes.detached.isNotEmpty()) {
        item(key = "detached:$path", contentType = "detached") {
            DetachedNotes(section.notes.detached, layout, actions::removeNote)
        }
    }
    if (state.file.hunks == null) {
        item(key = "none:$path", contentType = "none") {
            NoDiffRow { actions.openInBrowser("${ref.url}/files") }
        }
        return
    }
    val rows = state.content.rows
    val selected = selection?.takeIf { it.path == path }?.let(state.content::indicesOf)
    items(rows.size, key = { "$path:${rows[it].key}" }, contentType = { rows[it]::class }) { index ->
        when (val row = rows[index]) {
            is DiffRow.Line -> {
                Column {
                    CodeLine(
                        row,
                        layout,
                        isSelected = selected != null && index in selected,
                        onClick = { actions.selectLine(path, row) },
                    )
                    section.notes.byRow[row.key]?.forEach { note ->
                        NoteBubble(note, { actions.removeNote(note.id) }, notePadding(layout))
                    }
                }
            }

            is DiffRow.Gap -> {
                GapLine(row, state.loadingGap == row.index, layout, { actions.reveal(path, row) })
            }
        }
    }
}

private fun notePadding(layout: FileLayout) =
    Modifier.padding(start = layout.gutterWidth, top = 4.dp, end = 8.dp, bottom = 6.dp)

/** 書いた行が見つからないコメント。何について書いたかが分かるように、書いた時点のコードも見せる */
@Composable
private fun DetachedNotes(
    notes: List<Note>,
    layout: FileLayout,
    onRemove: (Int) -> Unit,
) {
    Column {
        notes.forEach { note ->
            Column(notePadding(layout), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NoteCode(note, layout.metrics.style)
                NoteBubble(note, { onRemove(note.id) }, showsRange = true)
            }
        }
    }
}

/** 入力欄やキーボードで一覧が短くなっても、選んだ行が隠れないように送る */
@Composable
private fun KeepSelectionVisible(
    selection: LineSelection?,
    sections: List<DiffSection>,
    listState: LazyListState,
) {
    LaunchedEffect(selection, listState) {
        if (selection == null) return@LaunchedEffect
        val index = sections.indexOfRow(selection.path, selection.last) ?: return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.viewportSize.height }.collect {
            val layout = listState.layoutInfo
            if (layout.visibleItemsInfo.isEmpty()) return@collect
            val item = layout.visibleItemsInfo.find { it.index == index }
            val bottom = layout.viewportEndOffset
            when {
                item != null -> listState.scrollBy((item.offset + item.size - bottom).coerceAtLeast(0).toFloat())
                index > listState.firstVisibleItemIndex -> listState.scrollToItem(index, -bottom / 2)
            }
        }
    }
}

@Composable
private fun KindRow(
    section: DiffSection.Kind,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val files = section.files
    Column(Modifier.background(colors.background)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 34.dp)
                    .padding(horizontal = 10.dp),
        ) {
            GlyphIcon(
                if (section.isOpen) Glyph.Down else Glyph.Next,
                if (section.isOpen) "閉じる" else "開く",
                size = 14.dp,
                tint = colors.subtle,
                strokeWidth = 2.4f,
            )
            Text(
                buildAnnotatedString {
                    append(section.kind.label)
                    withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) {
                        append(" ${files.size}")
                    }
                },
                style = OctavoTheme.type.label,
                modifier = Modifier.weight(1f),
            )
            Text(
                "+${files.sumOf { it.file.additions }} −${files.sumOf { it.file.deletions }}",
                style = OctavoTheme.type.metaCode,
                color = colors.subtle,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}

internal val FileKind.label: String
    get() =
        when (this) {
            FileKind.Source -> "通常"
            FileKind.Test -> "テスト"
            FileKind.Generated -> "生成ファイル"
        }

@Composable
private fun FileHeader(
    state: DiffFileState,
    onClick: () -> Unit,
    onToggleView: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClickLabel = if (state.isOpen) "閉じる" else "開く", onClick = onClick)
                        .heightIn(min = 34.dp)
                        .padding(start = 10.dp),
            ) {
                FileName(state, Modifier.weight(1f))
                ChangeCount(state.file)
            }
            ViewedCheck(state.isViewed, onToggleView, height = 34.dp)
        }
    }
}

/** 確認済みの印 */
@Composable
internal fun ViewedCheck(
    isViewed: Boolean,
    onToggle: () -> Unit,
    height: Dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(width = 42.dp, height = height)
                .toggleable(isViewed, role = Role.Checkbox) { onToggle() }
                .semantics { contentDescription = "確認済み" },
    ) { CheckMark(isViewed) }
}

/** ファイルの名前とディレクトリ。名前を変えたファイルでは、前の場所も見せる */
@Composable
internal fun FileName(
    state: DiffFileState,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.SemiBold,
) {
    val colors = OctavoTheme.colors
    val file = state.file
    Text(
        buildAnnotatedString {
            append(file.name)
            withStyle(SpanStyle(color = colors.subtle, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) {
                append(" ${file.directory}")
                file.previousPath?.let { append(" ← $it") }
            }
        },
        style = OctavoTheme.type.label.copy(fontWeight = weight),
        color = if (state.isViewed) colors.subtle else colors.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun ChangeCount(file: DiffFile) {
    if (file.additions + file.deletions == 0) return
    val colors = OctavoTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = colors.added)) { append("+${file.additions} ") }
            withStyle(SpanStyle(color = colors.removed)) { append("−${file.deletions}") }
        },
        style = OctavoTheme.type.metaCode,
        maxLines = 1,
    )
}

/** GitHub が差分を返さないファイル */
@Composable
private fun NoDiffRow(onClick: () -> Unit) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(horizontal = 10.dp),
    ) {
        Text("大きいファイルかバイナリ", style = OctavoTheme.type.body, color = colors.subtle, modifier = Modifier.weight(1f))
        GlyphIcon(Glyph.External, "ブラウザで開く", tint = colors.subtle)
    }
}

/** 差分の右下に浮かせる操作 */
@Composable
private fun Toolbar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        content = content,
        modifier =
            modifier
                .padding(insets)
                .padding(end = 8.dp + insets.calculateEndPadding(LayoutDirection.Ltr), bottom = 12.dp)
                .shadow(12.dp, CircleShape)
                .background(OctavoTheme.colors.raised, CircleShape)
                .padding(3.dp),
    )
}

/** ファイルの一覧を開く。確認済みの数で、進み具合も見せる */
@Composable
private fun FilesButton(
    progress: String,
    onClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(onClickLabel = "ファイルの一覧を開く", role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(start = 13.dp, end = 10.dp),
    ) {
        GlyphIcon(Glyph.Files, "ファイル", size = 16.dp)
        Text(progress, style = OctavoTheme.type.label.copy(fontWeight = FontWeight.Medium))
    }
}

/** コメントを渡す画面を開く。まだ渡していないコメントがあれば、印の色で数を見せる */
@Composable
private fun NotesButton(
    notes: List<Note>,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = notes.count { !it.isHanded }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(if (count > 0) colors.mark else Color.Transparent)
                .clickable(
                    enabled = notes.isNotEmpty(),
                    onClickLabel = "コメントを渡す",
                    role = Role.Button,
                    onClick = onClick,
                ).heightIn(min = 40.dp)
                .padding(horizontal = 15.dp),
    ) {
        Text(
            if (count > 0) "Claude $count" else "Claude",
            style = OctavoTheme.type.label,
            color = if (count > 0) colors.onMark else colors.subtle,
        )
    }
}

@Composable
private fun LineDisplayButton(
    lineDisplay: LineDisplay,
    onChange: (LineDisplay) -> Unit,
) {
    when (lineDisplay) {
        LineDisplay.Wrap -> {
            GlyphButton(Glyph.Wrap, "折り返して表示中", { onChange(LineDisplay.Scroll) }, glyphSize = 16.dp)
        }

        LineDisplay.Scroll -> {
            GlyphButton(Glyph.Scroll, "横に送って表示中", { onChange(LineDisplay.Wrap) }, glyphSize = 16.dp)
        }
    }
}
