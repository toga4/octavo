package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.treeGuides
import dev.clomie.octavo.core.code.treeIndent
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.NoteCount
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.notes.unhanded

/** 変更したファイルの一覧。ファイルを押すと、差分のその場所へ移る */
@Composable
internal fun DiffFilesPanel(
    state: DiffUiState,
    treeState: FileTreeState,
    onSelect: (String) -> Unit,
    onToggleView: (String) -> Unit,
    onShowTree: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noteCounts =
        state.notes
            .unhanded()
            .groupingBy { it.path }
            .eachCount()
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Header(state, treeState, onShowTree, onClose)
        HorizontalDivider(color = OctavoTheme.colors.line)
        LazyColumn(
            state = treeState.lazy,
            contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues(),
            modifier = Modifier.weight(1f),
        ) {
            items(
                treeState.rowsOf(state.files, state.display.showsFileTree),
                key = { it.key },
                contentType = { it::class },
            ) { row ->
                when (row) {
                    is FileTreeRow.Directory -> {
                        DirectoryRow(
                            row = row,
                            noteCount = row.files.sumOf { noteCounts[it.file.path] ?: 0 },
                            canMark = state.canMark,
                            onClick = { treeState.toggle(row) },
                        )
                    }

                    is FileTreeRow.File -> {
                        val path = row.state.file.path
                        val onToggle = { onToggleView(path) }
                        FileRow(row, noteCounts[path] ?: 0, { onSelect(path) }, onToggle.takeIf { state.canMark })
                    }
                }
            }
        }
    }
}

private val FileTreeRow.key: String
    get() =
        when (this) {
            is FileTreeRow.Directory -> path
            is FileTreeRow.File -> state.file.path
        }

@Composable
private fun Header(
    state: DiffUiState,
    treeState: FileTreeState,
    onShowTree: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.canMark) {
            GlyphIcon(Glyph.Check, "確認済み", size = 14.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 3f)
        } else {
            GlyphIcon(Glyph.Files, "ファイル", size = 14.dp, tint = OctavoTheme.colors.subtle)
        }
        Text(
            state.viewedCount,
            style = OctavoTheme.type.heading,
            modifier = Modifier.padding(start = 4.dp, end = 10.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        ) {
            val counts = state.files.groupingBy { it.file.kind }.eachCount()
            if (counts.size > 1) {
                FileKind.entries.filter { it in counts }.forEach { kind ->
                    KindToggle(kind, counts.getValue(kind), kind !in treeState.hiddenKinds) { treeState.toggle(kind) }
                }
            }
        }
        val isTree = state.display.showsFileTree
        val (glyph, description) = if (isTree) Glyph.Bullets to "リストで見る" else Glyph.Tree to "ツリーで見る"
        GlyphButton(glyph, description, { onShowTree(!isTree) }, tint = OctavoTheme.colors.subtle)
        GlyphButton(Glyph.Close, "閉じて差分に戻る", onClose)
    }
}

/** 種類ごとに、一覧に見せるかを切り替える */
@Composable
private fun KindToggle(
    kind: FileKind,
    count: Int,
    isShown: Boolean,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        // 見た目より広く押せるようにする
        modifier = Modifier.toggleable(isShown, role = Role.Switch) { onToggle() }.heightIn(min = 42.dp),
    ) {
        Text(
            buildAnnotatedString {
                append(kind.label)
                withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) { append(" $count") }
            },
            style = OctavoTheme.type.label.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = if (isShown) colors.text else colors.subtle,
            maxLines = 1,
            modifier =
                Modifier
                    .background(if (isShown) colors.raised else Color.Transparent, CircleShape)
                    .border(1.dp, if (isShown) colors.raised else colors.line, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DirectoryRow(
    row: FileTreeRow.Directory,
    noteCount: Int,
    canMark: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .treeGuides(row.depth, colors.line)
                .clickable(onClickLabel = if (row.isOpen) "閉じる" else "開く", role = Role.Button, onClick = onClick)
                .heightIn(min = 26.dp)
                .padding(start = treeIndent(row.depth), end = endSpace(canMark)),
    ) {
        GlyphIcon(
            if (row.isOpen) Glyph.Down else Glyph.Next,
            contentDescription = null,
            size = 13.dp,
            tint = colors.subtle,
            strokeWidth = 2.6f,
        )
        PathText(
            row.label,
            OctavoTheme.type.body.copy(fontSize = 12.5.sp),
            Modifier.weight(1f),
            color = if (row.files.all { it.isViewed }) colors.subtle else colors.text,
        )
        if (!row.isOpen) {
            if (noteCount > 0) NoteCount(noteCount)
            Text("${row.files.size}", style = OctavoTheme.type.meta, color = colors.subtle)
        }
        ChangeCount(row.files.sumOf { it.file.additions }, row.files.sumOf { it.file.deletions }, isMuted = true)
    }
}

@Composable
private fun FileRow(
    row: FileTreeRow.File,
    noteCount: Int,
    onSelect: () -> Unit,
    onToggleView: (() -> Unit)?,
) {
    val file = row.state.file
    val colors = OctavoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.treeGuides(row.depth, colors.line),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .clickable(onClick = onSelect)
                    .heightIn(min = 29.dp)
                    .padding(start = treeIndent(row.depth)),
        ) {
            ChangeIcon(file.change)
            FileLabel(
                file.treeLabel(colors.subtle),
                row.directory,
                color = if (row.state.isViewed) colors.subtle else colors.text,
                modifier = Modifier.weight(1f),
            )
            if (noteCount > 0) NoteCount(noteCount)
            ChangeCount(file.additions, file.deletions)
        }
        if (onToggleView == null) {
            Spacer(Modifier.width(endSpace(canMark = false)))
        } else {
            ViewedCheck(row.state.isViewed, onToggleView, height = 29.dp)
        }
    }
}

private fun DiffFile.treeLabel(previousColor: Color): AnnotatedString =
    buildAnnotatedString {
        val decoration = if (change == DiffFile.Change.Removed) TextDecoration.LineThrough else null
        withStyle(SpanStyle(textDecoration = decoration)) { append(name) }
        withStyle(SpanStyle(color = previousColor, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) {
            append(previousLabel)
        }
    }

/** ファイルの名前と、その後に続ける [directory]。幅が足りなければ、ディレクトリの初めから省く */
@Composable
private fun FileLabel(
    name: AnnotatedString,
    directory: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val label = OctavoTheme.type.label.copy(fontWeight = FontWeight.Medium)
    if (directory.isEmpty()) {
        Text(name, style = label, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    val meta = OctavoTheme.type.meta
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val rest =
            with(density) {
                maxWidth - DirectoryGap -
                    measurer
                        .measure(name, label)
                        .size.width
                        .toDp()
            }
        // 名前が長くても、どのディレクトリかを見分けられる幅は残す
        val width = maxOf(rest, DirectoryWidth)
        val tail =
            directory.pathTail {
                with(density) {
                    measurer
                        .measure(it, meta)
                        .size.width
                        .toDp()
                } <= width
            }
        Row(horizontalArrangement = Arrangement.spacedBy(DirectoryGap)) {
            Text(
                name,
                style = label,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
            )
            Text(
                tail,
                style = meta,
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = width).alignByBaseline(),
            )
        }
    }
}

/** GitHub と同じ形と色で、ファイルの変更の種類を見せる */
@Composable
private fun ChangeIcon(change: DiffFile.Change) {
    val colors = OctavoTheme.colors
    val (glyph, label, color) =
        when (change) {
            DiffFile.Change.Added -> Triple(Glyph.DiffAdded, "追加", colors.added)
            DiffFile.Change.Removed -> Triple(Glyph.DiffRemoved, "削除", colors.removed)
            DiffFile.Change.Moved -> Triple(Glyph.DiffMoved, "移動", colors.subtle)
            DiffFile.Change.Modified -> Triple(Glyph.DiffModified, "変更", colors.warning)
        }
    GlyphIcon(glyph, label, size = 15.dp, tint = color, strokeWidth = 2.2f)
}

/** 行数の右に空ける幅。確認済みの印があれば、その分を空けて、ディレクトリとファイルの行数の右端をそろえる */
private fun endSpace(canMark: Boolean): Dp = if (canMark) CHECK_WIDTH else 12.dp

private val DirectoryGap = 7.dp
private val DirectoryWidth = 64.dp
