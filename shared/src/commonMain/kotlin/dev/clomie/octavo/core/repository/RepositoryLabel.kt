package dev.clomie.octavo.core.repository

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import dev.clomie.octavo.core.github.RepositoryRef

/** リポジトリを選ぶ一覧に置く、リポジトリの名前 */
@Composable
fun RepositoryLabel(
    repository: RepositoryRef,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    val subtle = OctavoTheme.colors.subtle
    GlyphIcon(Glyph.Repository, null, size = 15.dp, tint = subtle, strokeWidth = 2.2f)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = subtle, fontWeight = FontWeight.Normal)) { append("${repository.owner}/") }
            append(repository.name)
        },
        style = OctavoTheme.type.label,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
