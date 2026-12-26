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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.code.isImagePath
import dev.clomie.octavo.core.code.treeGuides
import dev.clomie.octavo.core.code.treeIndent
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

@Composable
fun CodeRoute(
    viewModel: CodeViewModel,
    /** 見ている版と、その版が指すコミットで、ファイルを開く */
    onOpenFile: (path: String, revision: String?, commit: String?) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    CodeScreen(
        state,
        viewModel::perform,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onOpenFile = { onOpenFile(it, state.revision, state.commit) },
        onOpenSubmodule,
        actions,
        modifier,
    )
}

/** リポジトリのファイルの木。木の下に README を続ける */
@Composable
fun CodeScreen(
    state: CodeUiState,
    onPerform: (CodeAction) -> Unit,
    onRefresh: () -> Unit,
    onOpenFile: (path: String) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val rows = remember(state.folders, state.open) { codeRows(state.folders, state.open) }
    val tree = rememberLazyListState()
    ShowTarget(state.target, rows, tree, onShow = { onPerform(CodeAction.TargetShown) })
    Column(modifier.fillMaxSize()) {
        if (state.search == null) {
            Row(Modifier.heightIn(min = 40.dp).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { RefPicker(state, onPerform) }
                if (!state.isEmpty) {
                    GlyphButton(
                        Glyph.Search,
                        "ファイルを名前で探す",
                        onClick = { onPerform(CodeAction.Search("")) },
                        glyphSize = 17.dp,
                        tint = OctavoTheme.colors.subtle,
                    )
                }
            }
        } else {
            SearchBar(
                state.search.word,
                hint = "ファイルの名前",
                onChange = { onPerform(CodeAction.Search(it)) },
                onClose = { onPerform(CodeAction.CloseSearch) },
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        (state.progress.error ?: state.folderError)?.let { ErrorRow(it, onRefresh) }
        val word = state.search?.word.orEmpty()
        if (state.search != null && word.isNotBlank()) {
            SearchResult(state.search, onOpenFile, onRetry = { onPerform(CodeAction.Search(word)) })
        } else {
            RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), tree) {
                    if (state.isEmpty) item(key = "empty") { Notice("コミットがまだ無い") }
                    items(rows, key = { "entry:${it.entry.path}" }, contentType = { "row" }) { row ->
                        EntryRow(row, onPerform, onOpenFile, onOpenSubmodule)
                    }
                    state.readme?.let { readme(it, onOpenFile, actions) }
                }
            }
        }
    }
}

/** ブランチかタグを選ぶボタン */
@Composable
private fun RefPicker(
    state: CodeUiState,
    onPerform: (CodeAction) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val revision = Revision(state.revision ?: return, state.isTag)
    MenuChip(revision.label, "ブランチかタグを選ぶ", onClick = { isOpen = true }, glyph = revision.glyph)
    PickMenu(
        isOpen,
        Pick(
            picked = if (revision.isCommit) emptyList() else listOf(RefChoice(revision.name, state.isTag)),
            choices = state.refs,
            onFind = { onPerform(CodeAction.FindRefs(it)) },
            onPick = {
                isOpen = false
                onPerform(CodeAction.SelectRef(it))
            },
        ),
        hint = "ブランチかタグの名前",
        width = 288.dp,
        onClose = { isOpen = false },
    ) {
        GlyphIcon(if (it.isTag) Glyph.Tag else Glyph.Branch, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
        Text(
            it.name,
            style = OctavoTheme.type.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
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
        if (index >= 0) tree.requestScrollToItem(index, -tree.layoutInfo.viewportSize.height / 3)
        currentOnShow()
    }
}

@Composable
private fun EntryRow(
    row: CodeRow,
    onPerform: (CodeAction) -> Unit,
    onOpenFile: (path: String) -> Unit,
    onOpenSubmodule: (CodePlace) -> Unit,
) {
    val entry = row.entry
    val colors = OctavoTheme.colors
    val (label, onClick) =
        when (entry.kind) {
            CodeEntry.Kind.Folder -> {
                (if (row.isOpen) "閉じる" else "開く") to { onPerform(CodeAction.Toggle(entry.path)) }
            }

            CodeEntry.Kind.Submodule -> {
                "取り込んだリポジトリを開く" to { entry.submodule?.let(onOpenSubmodule) ?: Unit }
            }

            CodeEntry.Kind.File, CodeEntry.Kind.Link -> {
                "ファイルを開く" to { onOpenFile(entry.path) }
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
                .padding(start = treeIndent(row.depth), end = 12.dp),
    ) {
        EntryIcon(row)
        PathText(row.label, OctavoTheme.type.body, Modifier.weight(1f))
        if (row.isReading) GlyphIcon(Glyph.Running, "読み込み中", size = 14.dp, tint = colors.subtle)
    }
}

@Composable
private fun EntryIcon(row: CodeRow) {
    val subtle = OctavoTheme.colors.subtle
    when (row.entry.kind) {
        CodeEntry.Kind.Folder -> {
            GlyphIcon(if (row.isOpen) Glyph.Down else Glyph.Next, null, size = 13.dp, tint = subtle, strokeWidth = 2.6f)
        }

        CodeEntry.Kind.File -> {
            GlyphIcon(if (isImagePath(row.entry.path)) Glyph.Picture else Glyph.File, null, size = 13.dp, tint = subtle)
        }

        CodeEntry.Kind.Link -> {
            GlyphIcon(Glyph.Link, "シンボリックリンク", size = 13.dp, tint = subtle)
        }

        CodeEntry.Kind.Submodule -> {
            GlyphIcon(Glyph.Repository, "取り込んだリポジトリ", size = 13.dp, tint = subtle)
        }
    }
}

private fun LazyListScope.readme(
    readme: Document,
    onOpenFile: (path: String) -> Unit,
    actions: MarkdownActions,
) = item(key = "readme", contentType = "readme") {
    val colors = OctavoTheme.colors
    Column(Modifier.padding(top = 8.dp)) {
        HorizontalDivider(color = colors.line)
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "ファイルを開く", role = Role.Button) { onOpenFile(readme.path) }
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 12.dp),
        ) {
            GlyphIcon(Glyph.File, null, size = 13.dp, tint = colors.subtle)
            PathText(readme.path, OctavoTheme.type.label)
        }
        HorizontalDivider(color = colors.line)
        MarkdownView(readme.blocks, actions, Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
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
    LazyColumn(Modifier.fillMaxSize()) {
        search.error?.let { item(key = "error") { ErrorRow(it, onRetry) } }
        when {
            hits == null -> {
                if (search.error == null) item(key = "reading") { Notice("読み込み中") }
            }

            hits.isEmpty() -> {
                item(key = "none") { Notice("その名前のファイルが無い") }
            }

            else -> {
                items(hits, key = { "hit:$it" }, contentType = { "hit" }) { HitRow(it, onClick = { onOpenFile(it) }) }
            }
        }
        if (search.isCut) item(key = "cut") { Notice("ファイルが多いため、一部のファイルは名前で探せない") }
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
                .clickable(onClickLabel = "ファイルを開く", role = Role.Button, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(horizontal = 12.dp),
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

@Composable
private fun Notice(text: String) =
    Text(
        text,
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
    )
