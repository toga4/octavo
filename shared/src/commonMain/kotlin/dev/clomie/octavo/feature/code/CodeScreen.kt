package dev.clomie.octavo.feature.code

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.RefPicker
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.code.isImagePath
import dev.clomie.octavo.core.code.treeGuides
import dev.clomie.octavo.core.code.treeIndent
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.LoadingBox
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.Spinner
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.showInUpperThird
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.listing.Notice

@Composable
fun CodeRoute(
    viewModel: CodeViewModel,
    /** 見ている版と、その版が指すコミットで、ファイルを開く */
    onOpenFile: (path: String, revision: String?, commit: String?) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
    /** 見ている版の、ファイルかフォルダーの履歴を開く */
    onOpenHistory: (path: String, revision: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    CodeScreen(
        state,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onOpenFile = { onOpenFile(it, state.revision, state.commit) },
        onOpenSubmodule,
        onOpenHistory = { onOpenHistory(it, state.revision) },
        modifier,
    )
}

/** リポジトリのファイルの木 */
@Composable
fun CodeScreen(
    state: CodeUiState,
    onPerform: (CodeAction) -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: (path: String) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
    onOpenHistory: (path: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(state.folders, state.open) { codeRows(state.folders, state.open) }
    val tree = rememberLazyListState()
    ShowTarget(state.target, rows, tree, onShow = { onPerform(CodeAction.TargetShown) })
    Column(modifier.fillMaxSize()) {
        CodeBar(state, onPerform, onOpenHistory = { onOpenHistory("") })
        HorizontalDivider(color = OctavoTheme.colors.line)
        (state.progress.error ?: state.folderError)?.let { ErrorRow(it, onRefresh) }
        val word = state.search?.word.orEmpty()
        if (state.search != null && word.isNotBlank()) {
            SearchResult(state.search, onOpenFile, onRetry = { onPerform(CodeAction.Search(word)) })
        } else {
            RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), tree) {
                    if (state.isEmpty) item(key = "empty") { EmptyNotice(Glyph.Commit, "No commits yet") }
                    items(rows, key = { "entry:${it.entry.path}" }, contentType = { "row" }) { row ->
                        EntryRow(row, onPerform, onOpenFile, onOpenSubmodule, onOpenHistory)
                    }
                }
            }
        }
    }
}

/** 見る版を選ぶボタンと、履歴と検索のボタン。検索している間は、検索欄に変える */
@Composable
private fun CodeBar(
    state: CodeUiState,
    onPerform: (CodeAction) -> Unit,
    onOpenHistory: () -> Unit,
) {
    if (state.search == null) {
        ListBar(Modifier.padding(start = ScreenEdge)) {
            Box(Modifier.weight(1f)) {
                state.revision?.let { name ->
                    RefPicker(
                        Revision(name, state.isTag),
                        state.isDefault,
                        state.refs,
                        onFind = { onPerform(CodeAction.FindRefs(it)) },
                        onSelect = { onPerform(CodeAction.SelectRef(it)) },
                    )
                }
            }
            if (!state.isEmpty) {
                GlyphButton(
                    Glyph.History,
                    "History",
                    onClick = onOpenHistory,
                    glyphSize = 17.dp,
                    tint = OctavoTheme.colors.subtle,
                )
                GlyphButton(
                    Glyph.Filter,
                    "Go to file",
                    onClick = { onPerform(CodeAction.Search("")) },
                    glyphSize = 17.dp,
                    tint = OctavoTheme.colors.subtle,
                )
            }
        }
    } else {
        SearchBar(
            state.search.word,
            hint = "File name",
            onChange = { onPerform(CodeAction.Search(it)) },
            onClose = { onPerform(CodeAction.CloseSearch) },
            glyph = Glyph.Filter,
        )
    }
}

/** [target] の行が見えるまで送る */
@Composable
private fun ShowTarget(
    target: String?,
    rows: List<CodeRow>,
    tree: LazyListState,
    onShow: () -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(target, rows) {
        if (target == null) return@LaunchedEffect
        // 1 行にまとめたフォルダーでは、行のパスが [target] より短い
        val index = rows.indexOfLast { target == it.entry.path || target.startsWith("${it.entry.path}/") }
        if (index >= 0) tree.showInUpperThird(index)
        currentOnShow()
    }
}

@Composable
private fun EntryRow(
    row: CodeRow,
    onPerform: (CodeAction) -> Unit,
    onOpenFile: (path: String) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
    onOpenHistory: (path: String) -> Unit,
) {
    val entry = row.entry
    val colors = OctavoTheme.colors
    val (label, onClick) =
        when (entry.kind) {
            CodeEntry.Kind.Folder -> {
                (if (row.isOpen) "Collapse" else "Expand") to { onPerform(CodeAction.Toggle(entry.path)) }
            }

            CodeEntry.Kind.Submodule -> {
                "Open submodule" to { entry.submodule?.let(onOpenSubmodule) ?: Unit }
            }

            CodeEntry.Kind.File, CodeEntry.Kind.Link -> {
                "Open file" to { onOpenFile(entry.path) }
            }
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .treeGuides(row.depth, colors.line)
                .clickable(
                    enabled = entry.kind != CodeEntry.Kind.Submodule || entry.submodule != null,
                    onClickLabel = label,
                    role = Role.Button,
                    onClick = onClick,
                ).heightIn(min = 34.dp)
                .padding(start = treeIndent(row.depth), end = if (row.isOpen) 6.dp else 12.dp),
    ) {
        EntryIcon(row)
        PathText(row.label, OctavoTheme.type.body, Modifier.weight(1f))
        if (row.isReading) Spinner(size = 14.dp)
        if (row.isOpen) {
            GlyphButton(
                Glyph.History,
                "History of ${row.label}",
                onClick = { onOpenHistory(row.path) },
                // 行の高さを変えない
                size = 34.dp,
                glyphSize = 15.dp,
                tint = colors.subtle,
            )
        }
    }
}

@Composable
private fun EntryIcon(row: CodeRow) {
    val subtle = OctavoTheme.colors.subtle
    when (row.entry.kind) {
        CodeEntry.Kind.Folder -> {
            FoldMark(row.isOpen)
        }

        CodeEntry.Kind.File -> {
            GlyphIcon(if (isImagePath(row.entry.path)) Glyph.Picture else Glyph.File, null, size = 13.dp, tint = subtle)
        }

        CodeEntry.Kind.Link -> {
            GlyphIcon(Glyph.Link, "Symbolic link", size = 13.dp, tint = subtle)
        }

        CodeEntry.Kind.Submodule -> {
            GlyphIcon(Glyph.Repository, "Submodule", size = 13.dp, tint = subtle)
        }
    }
}

/** 名前で探して見つけたファイル */
@Composable
private fun SearchResult(
    search: FileSearch,
    onOpenFile: (path: String) -> Unit,
    onRetry: () -> Unit,
) {
    val hits = search.hits
    LoadingBox(isLoading = hits == null && search.error == null) {
        LazyColumn(Modifier.fillMaxSize()) {
            search.error?.let { item(key = "error") { ErrorRow(it, onRetry) } }
            if (hits?.isEmpty() == true) item(key = "none") { EmptyNotice(Glyph.Search, "No matching files") }
            items(hits.orEmpty(), key = { "hit:$it" }, contentType = { "hit" }) { path ->
                HitRow(path, onClick = { onOpenFile(path) })
            }
            if (search.isCut) item(key = "cut") { Notice("Too many files, so some can't be found by name") }
        }
    }
}

/** 見分けやすいように、名前を先に、フォルダーを後に見せる */
@Composable
private fun HitRow(
    path: String,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Open file", role = Role.Button, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(horizontal = ScreenEdge),
    ) {
        GlyphIcon(if (isImagePath(path)) Glyph.Picture else Glyph.File, null, size = 13.dp, tint = colors.subtle)
        Text(
            path.substringAfterLast('/'),
            style = OctavoTheme.type.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            path.substringBeforeLast('/', ""),
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
