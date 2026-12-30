package dev.clomie.octavo.core.actions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text

/** 画面の下に置く、承認を待っているワークフローの実行を始めるボタン */
@Composable
fun ApproveBar(
    enabled: Boolean,
    onApprove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        PillButton(
            onApprove,
            Modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
            enabled = enabled,
            color = colors.added,
        ) {
            GlyphIcon(Glyph.Check, null, size = 15.dp, strokeWidth = 3f)
            Text("Approve workflows to run")
        }
    }
}
