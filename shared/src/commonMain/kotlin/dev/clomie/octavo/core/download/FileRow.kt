package dev.clomie.octavo.core.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.platform.DownloadState

/**
 * 端末に保存できるファイル 1 つ。押すと保存する。
 *
 * 保存している間は [detail] の代わりに進み具合を見せ、右端のボタンでやめる。[onDownload] が null なら、保存できない。
 */
@Composable
fun FileRow(
    name: String,
    detail: String,
    state: DownloadState?,
    onDownload: (() -> Unit)?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    /** 長い名前が多い一覧で、[detail] を名前の下に置く */
    isTall: Boolean = false,
) {
    val colors = OctavoTheme.colors
    val running = state as? DownloadState.Running
    val label =
        when (state) {
            is DownloadState.Running -> state.toText()
            DownloadState.Failed -> "Download failed"
            DownloadState.Saved, null -> detail
        }
    val press =
        if (onDownload == null || running != null) {
            Modifier
        } else {
            Modifier.clickable(onClickLabel = "Download", role = Role.Button, onClick = onDownload)
        }
    Column(press.then(modifier).fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = if (isTall) 46.dp else 38.dp),
        ) {
            // スマートフォンにインストールできるファイルを、ほかと見分ける
            val glyph = if (name.endsWith(".apk")) Glyph.Package else Glyph.File
            GlyphIcon(glyph, null, size = 15.dp, tint = colors.subtle)
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = OctavoTheme.type.label,
                    color = if (onDownload == null) colors.subtle else colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
                if (isTall && label.isNotEmpty()) Detail(label, state)
            }
            if (!isTall) Detail(label, state)
            StateMark(state, onDownload != null, onCancel)
        }
        if (running != null) ProgressBar(running)
    }
}

@Composable
private fun Detail(
    text: String,
    state: DownloadState?,
) {
    val colors = OctavoTheme.colors
    Text(
        text,
        style = OctavoTheme.type.meta,
        color = if (state == DownloadState.Failed) colors.removed else colors.subtle,
        maxLines = 1,
    )
}

@Composable
private fun StateMark(
    state: DownloadState?,
    canDownload: Boolean,
    onCancel: () -> Unit,
) {
    val colors = OctavoTheme.colors
    when (state) {
        is DownloadState.Running -> {
            // 押せる範囲を広げたまま、印をほかの行とそろえる
            GlyphButton(
                Glyph.Close,
                "Cancel download",
                onCancel,
                Modifier.height(34.dp).offset(x = 12.dp),
                size = 38.dp,
                glyphSize = 14.dp,
                strokeWidth = 2.6f,
            )
        }

        DownloadState.Saved -> {
            GlyphIcon(Glyph.Check, "Downloaded", size = 15.dp, tint = colors.added, strokeWidth = 2.6f)
        }

        DownloadState.Failed -> {
            GlyphIcon(Glyph.Reload, null, size = 15.dp, tint = colors.removed)
        }

        null -> {
            if (canDownload) GlyphIcon(Glyph.Download, null, size = 15.dp, strokeWidth = 2.2f)
        }
    }
}

@Composable
private fun ProgressBar(running: DownloadState.Running) {
    val part = running.total?.let { (running.bytes.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
    Box(
        Modifier
            .padding(start = 24.dp, bottom = 5.dp)
            .fillMaxWidth()
            .height(3.dp)
            .background(OctavoTheme.colors.line, CircleShape),
    ) {
        Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(OctavoTheme.colors.added, CircleShape))
    }
}

private fun DownloadState.Running.toText() =
    if (total == null) fileSizeText(bytes) else "${fileSizeText(bytes)} / ${fileSizeText(total)}"
