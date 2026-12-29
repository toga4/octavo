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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.LineDisplayButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.rememberFindControl
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.unhanded

/** 差分の右下に浮かせる操作 */
@Composable
internal fun DiffToolbar(
    state: DiffUiState,
    /** 未解決の会話の数。まだ読んでいなければ null */
    unresolvedCount: Int?,
    listState: DiffListState,
    onOpenPanel: (DiffPanel) -> Unit,
    onOpenReview: () -> Unit,
    onShowTalks: (Boolean) -> Unit,
    onHideWhitespace: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Toolbar(modifier) {
        FilesButton(state.viewedCount, onClick = { onOpenPanel(DiffPanel.Files) })
        LineDisplayButton(listState.lineDisplay, onChange = { listState.lineDisplay = it })
        if (state.hasSpaceChanges) WhitespaceButton(state.display.hidesWhitespace, onHideWhitespace)
        TalksButton(unresolvedCount, state.display.showsTalks, onShowTalks)
        // 自分の PR へのコメントはコピーして使い、ほかの人の PR へのコメントはレビューとして送る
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

/** レビューを送る画面を開く。一緒に送るコメントが [count] 件あれば、印の色で数を見せる */
@Composable
private fun ReviewButton(
    count: Int,
    onClick: () -> Unit,
) {
    if (count == 0) {
        OutlinedPillButton(onClick) { Text("Review") }
    } else {
        val colors = OctavoTheme.colors
        PillButton(onClick, color = colors.mark, contentColor = colors.onMark) { Text("Review $count") }
    }
}

/** 差分の中を探す操作。読み終えるまでは null */
@Composable
internal fun rememberFindControl(
    state: DiffUiState,
    onPerform: (DiffAction) -> Unit,
): FindControl? {
    if (state.files.isEmpty()) return null
    return rememberFindControl(state.found, "Find in diff", state.hasUnread) { onPerform(DiffAction.Find(it)) }
}

/** 1 つのコミットの差分の右下に浮かせる操作 */
@Composable
internal fun CommitToolbar(
    state: DiffUiState,
    listState: DiffListState,
    onOpenFiles: () -> Unit,
    onHideWhitespace: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Toolbar(modifier) {
        FilesButton(state.viewedCount, onClick = onOpenFiles)
        LineDisplayButton(listState.lineDisplay, onChange = { listState.lineDisplay = it })
        if (state.hasSpaceChanges) WhitespaceButton(state.display.hidesWhitespace, onHideWhitespace)
    }
}

/**
 * 差分を読んだ後に push があったことを知らせ、押すと読み直す。
 *
 * 読み直すと、読んでいる位置と開いた行が消えるため、利用者が押すまで待つ。
 */
@Composable
internal fun NewCommitButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .shadow(12.dp, CircleShape)
                .background(colors.text, CircleShape)
                .clickable(onClickLabel = "Reload diff", role = Role.Button, onClick = onClick)
                .heightIn(min = 36.dp)
                .padding(start = 12.dp, end = 15.dp),
    ) {
        GlyphIcon(Glyph.Reload, contentDescription = null, size = 15.dp, tint = colors.background, strokeWidth = 2.4f)
        Text("New commits", style = OctavoTheme.type.label, color = colors.background)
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

/** ファイルの一覧を開く。確認済みの数で、進み具合も見せる */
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
                .clickable(onClickLabel = "Show files", role = Role.Button, onClick = onClick)
                .heightIn(min = 40.dp)
                .padding(start = 13.dp, end = 10.dp),
    ) {
        GlyphIcon(Glyph.Files, "Files", size = 16.dp)
        Text(viewedCount, style = OctavoTheme.type.label.copy(fontWeight = FontWeight.Medium))
    }
}

/** 空白だけの変更を、隠すか見せる。隠していることを、斜線の付いた薄いアイコンで示す */
@Composable
private fun WhitespaceButton(
    isHidden: Boolean,
    onHide: (Boolean) -> Unit,
) = Box(
    contentAlignment = Alignment.Center,
    modifier =
        Modifier
            .clip(CircleShape)
            .toggleable(isHidden, role = Role.Switch, onValueChange = onHide)
            .size(40.dp),
) {
    GlyphIcon(
        if (isHidden) Glyph.SpaceOff else Glyph.Space,
        "Hide whitespace",
        size = 16.dp,
        tint = if (isHidden) OctavoTheme.colors.subtle else OctavoTheme.colors.text,
    )
}

/** 差分の中の会話を、見せるか隠す。隠していても、未解決の数は見せる */
@Composable
private fun TalksButton(
    unresolvedCount: Int?,
    isShown: Boolean,
    onShow: (Boolean) -> Unit,
) {
    val colors = OctavoTheme.colors
    val tint =
        when {
            !isShown || unresolvedCount == null -> colors.subtle
            unresolvedCount == 0 -> colors.added
            else -> colors.removed
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .toggleable(isShown, role = Role.Switch, onValueChange = onShow)
                .heightIn(min = 40.dp)
                .padding(start = 8.dp, end = 12.dp),
    ) {
        GlyphIcon(
            if (isShown) Glyph.Talk else Glyph.TalkOff,
            "Conversations in the diff",
            size = 16.dp,
            tint = tint,
            strokeWidth = 2.2f,
        )
        Text(
            "${unresolvedCount ?: ""}",
            style = OctavoTheme.type.label.copy(fontWeight = FontWeight.Medium),
            color = if (isShown) colors.text else colors.subtle,
        )
    }
}

/** コメントをコピーする画面を開く。まだコピーしていないコメントがあれば、印の色で数を見せる */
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
                    onClickLabel = "View comments to copy",
                    role = Role.Button,
                    onClick = onClick,
                ).heightIn(min = 40.dp)
                .padding(horizontal = 15.dp),
    ) {
        Text(
            if (count > 0) "Comments $count" else "Comments",
            style = OctavoTheme.type.label,
            color = if (count > 0) colors.onMark else colors.subtle,
        )
    }
}
