package dev.clomie.octavo.core.release

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.download.FileRow
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.text.countText

/** Release の種類の札。古い版には付けない。[isFilled] なら、色で塗って目立たせる */
@Composable
fun ReleaseMark(
    kind: ReleaseKind,
    modifier: Modifier = Modifier,
    isFilled: Boolean = false,
) {
    val colors = OctavoTheme.colors
    val (label, color) =
        when (kind) {
            ReleaseKind.Latest -> "Latest" to colors.added
            ReleaseKind.Prerelease -> "Pre-release" to colors.accent
            ReleaseKind.Draft -> "Draft" to colors.subtle
            ReleaseKind.Published -> return
        }
    val type = OctavoTheme.type.label
    if (isFilled) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                modifier.background(color, CircleShape).heightIn(min = 26.dp).padding(horizontal = 11.dp),
        ) { Text(label, style = type, color = colors.background, maxLines = 1) }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                modifier.border(1.dp, color, CircleShape).heightIn(min = 20.dp).padding(horizontal = 8.dp),
        ) { Text(label, style = type.copy(fontSize = 11.sp), color = color, maxLines = 1) }
    }
}

/** Release のファイル 1 つ。押すと端末に保存する。[isTall] なら、大きさと保存した回数を名前の下に置く */
@Composable
fun ReleaseFileRow(
    file: ReleaseFile,
    state: DownloadState?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    isTall: Boolean = false,
) {
    val count = file.downloadCount?.takeIf { isTall }?.let { countText(it, "download") }
    FileRow(
        file.name,
        listOfNotNull(file.bytes?.let(::fileSizeText), count).joinToString(" · "),
        state,
        onDownload,
        onCancel,
        modifier,
        isTall,
    )
}
