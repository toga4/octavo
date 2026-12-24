package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.FileKind

@Composable
internal fun KindRow(
    kind: FileKind,
    files: List<DiffFileState>,
    isOpen: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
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
                if (isOpen) Glyph.Down else Glyph.Next,
                if (isOpen) "閉じる" else "開く",
                size = 14.dp,
                tint = colors.subtle,
                strokeWidth = 2.4f,
            )
            Text(
                buildAnnotatedString {
                    append(kind.label)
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

@Composable
internal fun FileHeader(
    state: DiffFileState,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val file = state.file
    Column(Modifier.background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (state.isOpen) "閉じる" else "開く", onClick = onClick)
                    .heightIn(min = 34.dp)
                    .padding(horizontal = 10.dp),
        ) {
            FileName(file, Modifier.weight(1f))
            if (file.additions + file.deletions > 0) ChangeCount(file)
        }
    }
}

/** ファイルの名前とディレクトリ。名前を変えたファイルでは、前の場所も見せる */
@Composable
internal fun FileName(
    file: DiffFile,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Text(
        buildAnnotatedString {
            append(file.name)
            withStyle(SpanStyle(color = colors.subtle, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) {
                append(" ${file.directory}")
                file.previousPath?.let { append(" ← $it") }
            }
        },
        style = OctavoTheme.type.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

internal val FileKind.label: String
    get() =
        when (this) {
            FileKind.Source -> "通常"
            FileKind.Test -> "テスト"
            FileKind.Generated -> "生成ファイル"
        }

@Composable
internal fun ChangeCount(file: DiffFile) {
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
                .padding(horizontal = 10.dp),
    ) {
        Text(label, style = OctavoTheme.type.body, color = colors.subtle, modifier = Modifier.weight(1f))
        GlyphIcon(Glyph.External, "ブラウザで開く", tint = colors.subtle)
    }
}
