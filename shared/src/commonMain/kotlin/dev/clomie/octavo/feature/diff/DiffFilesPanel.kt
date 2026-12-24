package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.FileKind

/** 変更したファイルの一覧。押すと、差分のその場所へ移る */
@Composable
fun DiffFilesPanel(
    state: DiffUiState,
    onSelect: (String) -> Unit,
    onToggleView: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    var foldedKinds by remember { mutableStateOf(emptySet<FileKind>()) }
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    append("ファイル")
                    withStyle(SpanStyle(color = colors.subtle, fontSize = 12.5.sp, fontWeight = FontWeight.Normal)) {
                        append(" ${state.viewedCount}")
                    }
                },
                style = OctavoTheme.type.heading,
                modifier = Modifier.weight(1f),
            )
            GlyphButton(Glyph.Close, "閉じて差分に戻る", onClose)
        }
        HorizontalDivider(color = colors.line)
        LazyColumn(
            contentPadding = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues(),
            modifier = Modifier.weight(1f),
        ) {
            for (kind in FileKind.entries) {
                val files = state.files.filter { it.file.kind == kind }
                if (files.isEmpty()) continue
                val isOpen = kind !in foldedKinds
                val noteCounts =
                    state.notes
                        .filterNot { it.isHanded }
                        .groupingBy { it.path }
                        .eachCount()
                stickyHeader(key = kind, contentType = "kind") {
                    KindHeader(kind, files.size, isOpen) {
                        foldedKinds = if (isOpen) foldedKinds + kind else foldedKinds - kind
                    }
                }
                if (isOpen) {
                    items(files, key = { it.file.path }, contentType = { "file" }) { file ->
                        FileRow(
                            file,
                            noteCounts[file.file.path] ?: 0,
                            { onSelect(file.file.path) },
                            { onToggleView(file.file.path) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KindHeader(
    kind: FileKind,
    count: Int,
    isOpen: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 30.dp)
                .padding(horizontal = 12.dp),
    ) {
        Text(
            buildAnnotatedString {
                append(kind.label)
                withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) { append(" $count") }
            },
            style = OctavoTheme.type.label.copy(fontSize = 12.sp),
            modifier = Modifier.weight(1f),
        )
        GlyphIcon(
            if (isOpen) Glyph.Down else Glyph.Next,
            if (isOpen) "閉じる" else "開く",
            size = 14.dp,
            tint = colors.subtle,
            strokeWidth = 2.4f,
        )
    }
}

@Composable
private fun FileRow(
    state: DiffFileState,
    noteCount: Int,
    onSelect: () -> Unit,
    onToggleView: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .weight(1f)
                    .clickable(onClick = onSelect)
                    .heightIn(min = 32.dp)
                    .padding(start = 12.dp),
        ) {
            FileName(state, Modifier.weight(1f), FontWeight.Medium)
            if (noteCount > 0) NoteCount(noteCount)
            ChangeCount(state.file)
        }
        ViewedCheck(state.isViewed, onToggleView, height = 32.dp)
    }
}

/** まだ渡していないコメントの数 */
@Composable
private fun NoteCount(count: Int) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .height(17.dp)
                .widthIn(min = 17.dp)
                .background(colors.mark, CircleShape)
                .padding(horizontal = 5.dp)
                .semantics { contentDescription = "渡していないコメント" },
    ) { Text("$count", style = OctavoTheme.type.label.copy(fontSize = 11.sp), color = colors.onMark) }
}
