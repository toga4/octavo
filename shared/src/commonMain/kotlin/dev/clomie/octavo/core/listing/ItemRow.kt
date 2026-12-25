package dev.clomie.octavo.core.listing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/** 一覧の 1 行。左端に状態のアイコンを、題名の下に、番号・[details]・更新した時刻を並べる */
@Composable
fun ItemRow(
    look: StateLook,
    title: String,
    ref: ItemRef,
    updatedAt: Instant,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    details: @Composable RowScope.() -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(modifier.clickable(onClick = onClick)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 11.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
        ) {
            GlyphIcon(
                look.glyph,
                look.label,
                Modifier.padding(top = 2.dp),
                size = 15.dp,
                tint = look.color,
                strokeWidth = 2.4f,
            )
            Column(Modifier.weight(1f)) {
                Text(title, style = type.item)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 9.dp),
                    ) {
                        Text("${ref.repo} #${ref.number}", style = type.meta, color = colors.subtle, maxLines = 1)
                        details()
                    }
                    Text((now - updatedAt).toShortText(), style = type.meta, color = colors.subtle, maxLines = 1)
                }
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

/** 会話の数などの、アイコンと短い文字 */
@Composable
fun CountMark(
    glyph: Glyph,
    description: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        GlyphIcon(glyph, null, size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
        Text(
            text,
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
