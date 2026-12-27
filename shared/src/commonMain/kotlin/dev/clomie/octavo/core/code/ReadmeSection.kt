package dev.clomie.octavo.core.code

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
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView

/** 一覧の下に続ける README。[label] を押すと、そのファイルを開く */
@Composable
fun ReadmeSection(
    readme: Document,
    label: String,
    onOpen: () -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Open file", role = Role.Button, onClick = onOpen)
                    .heightIn(min = 36.dp)
                    .padding(horizontal = ScreenEdge),
        ) {
            GlyphIcon(Glyph.File, null, size = 13.dp, tint = colors.subtle)
            PathText(label, OctavoTheme.type.label)
        }
        HorizontalDivider(color = colors.line)
        MarkdownView(readme.blocks, actions, Modifier.padding(horizontal = ScreenEdge, vertical = 12.dp))
    }
}
