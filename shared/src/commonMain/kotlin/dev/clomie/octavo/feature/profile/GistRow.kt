package dev.clomie.octavo.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.repository.LanguageMark
import dev.clomie.octavo.core.repository.SubtleLine
import dev.clomie.octavo.core.text.toShortCount
import kotlin.time.Instant

/** 固定した Gist。リポジトリの紹介と同じ形で並べる */
@Composable
internal fun GistRow(
    gist: ShowcaseItem.Gist,
    now: Instant,
    onClick: () -> Unit,
) = ListRow(
    time = gist.updatedAt,
    now = now,
    onClick = onClick,
    icon = {
        GlyphIcon(
            Glyph.Code,
            "Gist",
            Modifier.centerOnFirstLine(OctavoTheme.type.item, 15.dp),
            size = 15.dp,
            tint = OctavoTheme.colors.subtle,
        )
    },
    title = {
        Text(
            gist.title,
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        gist.description?.let { SubtleLine(it, maxLines = 2) }
    },
) {
    gist.language?.let { LanguageMark(it) }
    if (gist.stars > 0) CountMark(Glyph.Star, "star ${gist.stars}", gist.stars.toShortCount())
}
