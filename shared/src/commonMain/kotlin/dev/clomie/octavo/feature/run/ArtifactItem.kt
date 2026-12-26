package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.download.FileRow
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.time.toShortText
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
    val left = artifact.expiresAt?.let { it - now }
    val isExpired = artifact.isExpired || left?.isPositive() == false
    val term = if (isExpired) "期限切れ" else left?.let { "あと ${it.toShortText()}" }
    Column(modifier) {
        FileRow(
            artifact.name,
            listOfNotNull(fileSizeText(artifact.bytes), term).joinToString(" · "),
            state,
            onDownload.takeUnless { isExpired },
            onCancel,
            Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}
