package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

@Composable
internal fun AlertBlock(
    alert: MarkdownBlock.Alert,
    style: TextStyle,
    actions: MarkdownActions,
) {
    val color = alert.kind.color(OctavoTheme.colors)
    Column(Modifier.besideBar(color).padding(vertical = 2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(alert.kind.glyph, null, size = 15.dp, tint = color)
            Text(
                AnnotatedString(alert.kind.name).withLead(),
                style = style.copy(fontWeight = FontWeight.SemiBold),
                color = color,
            )
        }
        Lead(LocalBodyLead.current.next("\n")) { Blocks(alert.content, style, actions) }
    }
}

internal val MarkdownBlock.Alert.Kind.glyph: Glyph
    get() =
        when (this) {
            MarkdownBlock.Alert.Kind.Note -> Glyph.Info
            MarkdownBlock.Alert.Kind.Tip -> Glyph.Tip
            MarkdownBlock.Alert.Kind.Important -> Glyph.Important
            MarkdownBlock.Alert.Kind.Warning -> Glyph.Warning
            MarkdownBlock.Alert.Kind.Caution -> Glyph.Caution
        }

internal fun MarkdownBlock.Alert.Kind.color(colors: OctavoColors): Color =
    when (this) {
        MarkdownBlock.Alert.Kind.Note -> colors.accent
        MarkdownBlock.Alert.Kind.Tip -> colors.added
        MarkdownBlock.Alert.Kind.Important -> colors.done
        MarkdownBlock.Alert.Kind.Warning -> colors.warning
        MarkdownBlock.Alert.Kind.Caution -> colors.removed
    }
