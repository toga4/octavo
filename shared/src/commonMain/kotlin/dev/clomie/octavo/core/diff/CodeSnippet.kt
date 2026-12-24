package dev.clomie.octavo.core.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme

/** コメントを付けた行のコード。共通の字下げを除いて見せる */
@Composable
fun CodeSnippet(
    lines: List<String>,
    side: DiffSide,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Text(
        lines.joinToString("\n") { it.expandTabs() }.trimIndent(),
        style = style,
        modifier =
            modifier
                .fillMaxWidth()
                .background(
                    if (side == DiffSide.After) colors.addedBackground else colors.removedBackground,
                    RoundedCornerShape(6.dp),
                ).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
