package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.ReviewButton
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.settings.LineDisplay

/** 差分の右下に浮かせる操作 */
@Composable
internal fun DiffToolbar(
    state: DiffUiState,
    listState: DiffListState,
    onOpenPanel: (DiffPanel) -> Unit,
    onOpenReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Toolbar(modifier) {
        FilesButton(state.viewedCount, onClick = { onOpenPanel(DiffPanel.Files) })
        LineDisplayButton(listState.lineDisplay, onChange = { listState.lineDisplay = it })
        // 自分の PR へのコメントは Claude に渡し、ほかの人の PR へのコメントはレビューとして送る
        when (state.isMine) {
            true -> {
                NotesButton(state.notes, onClick = { onOpenPanel(DiffPanel.Notes) })
            }

            false -> {
                ReviewButton(state.notes.unhanded().size, onOpenReview)
            }

            null -> {}
        }
    }
}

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

/** ファイルツリーを開く。確認済みの数で、進み具合も見せる */
@Composable
private fun FilesButton(
    viewedCount: String,
    onClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(onClickLabel = "ファイルツリーを開く", role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(start = 13.dp, end = 10.dp),
    ) {
        GlyphIcon(Glyph.Files, "ファイル", size = 16.dp)
        Text(viewedCount, style = OctavoTheme.type.label.copy(fontWeight = FontWeight.Medium))
    }
}

/** コメントを渡す画面を開く。まだ渡していないコメントがあれば、印の色で数を見せる */
@Composable
private fun NotesButton(
    notes: List<Note>,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = notes.unhanded().size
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
