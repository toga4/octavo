package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.diff.FileKind

@Composable
internal fun KindRow(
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
                    .clickable(
                        onClickLabel = if (section.isOpen) "Collapse" else "Expand",
                        role = Role.Button,
                        onClick = onClick,
                    ).heightIn(min = 34.dp)
                    .padding(horizontal = ScreenEdge),
        ) {
            FoldMark(section.isOpen)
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
                "+${files.sumOf { it.file.additions }} -${files.sumOf { it.file.deletions }}",
                style = OctavoTheme.type.metaCode,
                color = colors.subtle,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}

@Composable
internal fun FileHeader(
    state: DiffFileState,
    /** 未解決の会話の数 */
    unresolvedCount: Int,
    onClick: () -> Unit,
    /** 確認済みの印を付けられなければ null */
    onToggleView: (() -> Unit)?,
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
                        .clickable(onClickLabel = if (state.isOpen) "Collapse" else "Expand", onClick = onClick)
                        .heightIn(min = 34.dp)
                        .padding(start = ScreenEdge, end = if (onToggleView == null) ScreenEdge else 0.dp),
            ) {
                FoldMark(state.isOpen)
                FileName(state, Modifier.weight(1f))
                ChangeCount(state.file.additions, state.file.deletions)
                if (unresolvedCount > 0) UnresolvedCount(unresolvedCount)
            }
            if (onToggleView != null) ViewedCheck(state.isViewed, onToggleView, height = 34.dp)
        }
    }
}

@Composable
private fun UnresolvedCount(count: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "Unresolved conversations: $count" },
    ) {
        GlyphIcon(Glyph.Talk, null, size = 12.dp, tint = OctavoTheme.colors.removed, strokeWidth = 2.6f)
        Text("$count", style = OctavoTheme.type.label.copy(fontSize = 11.5.sp))
    }
}

internal val CHECK_WIDTH = 42.dp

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
                .size(width = CHECK_WIDTH, height = height)
                .toggleable(isViewed, role = Role.Checkbox) { onToggle() }
                .semantics { contentDescription = "Viewed" },
    ) { CheckMark(isViewed) }
}

/** ファイルの名前とディレクトリ。名前を変えたファイルでは、前の場所も見せる */
@Composable
internal fun FileName(
    state: DiffFileState,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val file = state.file
    Text(
        buildAnnotatedString {
            append(file.name)
            withStyle(SpanStyle(color = colors.subtle, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) {
                append(" ${file.directory}")
                append(file.previousLabel)
            }
        },
        style = OctavoTheme.type.label,
        color = if (state.isViewed) colors.subtle else colors.text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** 名前を変えたか、移したファイルの、前の場所。今のパスと同じ部分は省く */
internal val DiffFile.previousLabel: String
    get() = previousPath?.let { " ← ${it.removePrefix(commonDirectory(it, path))}" }.orEmpty()

internal val FileKind.label: String
    get() =
        when (this) {
            FileKind.Source -> "Source"
            FileKind.Test -> "Tests"
            FileKind.Generated -> "Generated"
        }

/** 変えたファイルが無い差分 */
@Composable
internal fun EmptyRow() {
    EmptyNotice(Glyph.Files, "No changed files")
}

/** GitHub が差分を返さず、ブラウザで見るしかないファイル */
@Composable
internal fun BrowserRow(
    label: String,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(horizontal = ScreenEdge),
    ) {
        Text(label, style = OctavoTheme.type.body, color = colors.subtle, modifier = Modifier.weight(1f))
        GlyphIcon(Glyph.External, "Open in browser", tint = colors.subtle)
    }
}
