package dev.clomie.octavo.feature.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.download.fileSizeText
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/** 成果物 1 つ。押すと端末に保存する。保存を始めたら、印を変える */
@Composable
internal fun ArtifactItem(
    artifact: Artifact,
    isDownloaded: Boolean,
    now: Instant,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val left = artifact.expiresAt?.let { it - now }
    val isExpired = artifact.isExpired || left?.isPositive() == false
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(!isExpired, onClickLabel = "端末に保存する", role = Role.Button, onClick = onDownload)
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 12.dp),
        ) {
            GlyphIcon(Glyph.Package, null, size = 15.dp, tint = colors.subtle)
            Text(
                artifact.name,
                style = OctavoTheme.type.label,
                color = if (isExpired) colors.subtle else colors.text,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
            val term = if (isExpired) "期限切れ" else left?.let { "あと ${it.toShortText()}" }
            Text(
                listOfNotNull(fileSizeText(artifact.bytes), term).joinToString(" · "),
                style = OctavoTheme.type.meta,
                color = colors.subtle,
            )
            if (isDownloaded) {
                GlyphIcon(Glyph.Check, "保存を始めた", size = 15.dp, tint = colors.added, strokeWidth = 2.6f)
            } else if (!isExpired) {
                GlyphIcon(Glyph.Download, null, size = 15.dp, strokeWidth = 2.2f)
            }
        }
        HorizontalDivider(color = colors.line)
    }
}
