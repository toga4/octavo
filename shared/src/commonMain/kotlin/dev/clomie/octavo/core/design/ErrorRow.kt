package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** 失敗の理由を見せる行。押すとやり直す */
@Composable
fun ErrorRow(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.removedBackground)
                .then(
                    if (onRetry ==
                        null
                    ) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = "もう一度", role = Role.Button, onClick = onRetry)
                    },
                ).padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(message, style = OctavoTheme.type.body, color = colors.removed, modifier = Modifier.weight(1f))
        if (onRetry != null) GlyphIcon(Glyph.Reload, contentDescription = null, tint = colors.removed)
    }
}
