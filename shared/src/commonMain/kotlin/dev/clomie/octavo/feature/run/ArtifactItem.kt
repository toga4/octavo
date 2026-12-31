package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.download.FileRow
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toLeftText
import kotlin.time.Instant

/** 成果物 1 つと、GitHub が消すまでの時間 */
@Composable
internal fun ArtifactItem(
    artifact: Artifact,
    state: DownloadState?,
    now: Instant,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expiresAt = artifact.expiresAt
    val isExpired = artifact.isExpired || (expiresAt != null && expiresAt <= now)
    val term = if (isExpired) "Expired" else expiresAt?.toLeftText(now, LocalDatePattern.current)
    Column(modifier) {
        FileRow(
            artifact.name,
            listOfNotNull(fileSizeText(artifact.bytes), term).joinToString(" · "),
            state,
            onDownload.takeUnless { isExpired },
            onCancel,
            Modifier.padding(horizontal = ScreenEdge),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}
