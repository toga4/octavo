package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** マージの向きと、変更の量 */
@Composable
internal fun BranchLine(
    pull: Pull,
    onCopy: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = OctavoTheme.type.code(12.sp, FontWeight.Medium)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 7.dp),
    ) {
        // 長い名前どうしは、残りの幅を分け合って末尾を省く
        BranchName(
            pull.base,
            if (pull.isBaseFrozen) colors.removed else colors.subtle,
            Modifier.weight(1f, fill = false),
        ) {
            if (pull.isBaseFrozen) {
                GlyphIcon(
                    Glyph.Forbidden,
                    "Updates are blocked",
                    size = 12.dp,
                    tint = colors.removed,
                    strokeWidth = 2.6f,
                )
            }
        }
        GlyphIcon(Glyph.Into, "from", size = 13.dp, tint = colors.subtle, strokeWidth = 2.4f)
        BranchName(
            pull.head,
            colors.accent,
            Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = "Copy branch name", role = Role.Button) { onCopy(pull.head) },
        ) { GlyphIcon(Glyph.Copy, null, size = 12.dp, tint = colors.accent, strokeWidth = 2.2f) }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.File, "Files changed", size = 12.dp, tint = colors.subtle, strokeWidth = 2.2f)
                Text("${pull.changedFiles}", style = count, color = colors.subtle, maxLines = 1)
            }
            Text("+${pull.additions}", style = count, color = colors.added, maxLines = 1)
            Text("-${pull.deletions}", style = count, color = colors.removed, maxLines = 1)
        }
    }
}

@Composable
private fun BranchName(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .background(OctavoTheme.colors.surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            name,
            style = OctavoTheme.type.metaCode,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing()
    }
}
