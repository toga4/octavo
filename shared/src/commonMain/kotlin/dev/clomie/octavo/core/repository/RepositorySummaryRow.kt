package dev.clomie.octavo.core.repository

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.text.toShortCount
import kotlin.time.Instant

/** リポジトリの紹介の 1 行。[owner] のページに並べるときは、持ち主の名前を省く */
@Composable
fun RepositorySummaryRow(
    repository: RepositorySummary,
    owner: String?,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = ListRow(
    time = repository.pushedAt,
    now = now,
    onClick = onClick,
    icon = { KindIcon(repository.traits) },
    title = {
        Name(repository, owner)
        repository.traits.source?.let { SubtleLine("Forked from $it") }
        repository.description?.let { SubtleLine(it, maxLines = 2) }
    },
    modifier = modifier,
) {
    repository.language?.let { LanguageMark(it, Modifier.weight(1f, fill = false)) }
    PopularityMarks(repository.popularity)
}

@Composable
private fun KindIcon(traits: RepositoryTraits) {
    val (glyph, label) =
        when {
            traits.isArchived -> Glyph.Package to "Archived"
            traits.isFork -> Glyph.Fork to "fork"
            else -> Glyph.Repository to null
        }
    GlyphIcon(
        glyph,
        label,
        Modifier.centerOnFirstLine(OctavoTheme.type.item, 15.dp),
        size = 15.dp,
        tint = OctavoTheme.colors.subtle,
    )
}

@Composable
private fun Name(
    repository: RepositorySummary,
    owner: String?,
) {
    val colors = OctavoTheme.colors
    val ref = repository.ref
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                if (!ref.owner.equals(owner, ignoreCase = true)) {
                    withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) {
                        append("${ref.owner}/")
                    }
                }
                append(ref.name)
            },
            style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (repository.traits.isPrivate) {
            GlyphIcon(Glyph.Lock, "Private", size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
        }
    }
}

/** 名前の下に続ける、薄い色の文 */
@Composable
fun SubtleLine(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) = Text(
    text,
    style = OctavoTheme.type.meta,
    color = OctavoTheme.colors.subtle,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier.padding(top = 1.dp),
)

@Composable
fun LanguageMark(
    language: Language,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Box(Modifier.size(9.dp).background(language.color?.solid ?: colors.subtle, CircleShape))
        Text(
            language.name,
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** star と fork の数。0 は、行を短くするために省く */
@Composable
private fun PopularityMarks(popularity: Popularity) {
    val (stars, forks) = popularity
    if (stars > 0) CountMark(Glyph.Star, "star $stars", stars.toShortCount())
    if (forks > 0) CountMark(Glyph.Fork, "fork $forks", forks.toShortCount())
}
