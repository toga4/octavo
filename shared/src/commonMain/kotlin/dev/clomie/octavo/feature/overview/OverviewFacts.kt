package dev.clomie.octavo.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.checks.ChecksIcon
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.FactLabel
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.listing.AuthorMark
import dev.clomie.octavo.core.repository.LanguageMark
import dev.clomie.octavo.core.text.toShortCount
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/** 最近の動きと、使っている言語・貢献した人・ライセンス。コミット・ブランチ・Release は、右の端に総数を置く */
@Composable
internal fun OverviewFacts(
    languages: List<LanguageShare>,
    latest: LatestCommit,
    release: LatestRelease?,
    credits: OverviewCredits,
    details: OverviewDetails,
    now: Instant,
    onOpenHistory: () -> Unit,
    onOpenBranches: () -> Unit,
    onOpenRelease: (ReleaseRef) -> Unit,
    onOpenFile: (path: String) -> Unit,
) = FactPanel {
    CommitLine(latest, details.checks, details.commits, now, onOpenHistory)
    BranchLine(latest.root, details.branches, onOpenBranches)
    release?.let { ReleaseLine(it, details.releases, now, onClick = { onOpenRelease(it.ref) }) }
    if (languages.isNotEmpty()) LanguagesLine(languages)
    if (credits.contributors.isNotEmpty()) ContributorsLine(credits.contributors)
    credits.license?.let { LicenseLine(it, onClick = { onOpenFile(it.path) }) }
}

/** 左の端に [glyph] を、右の端に総数の [total] を置く行 */
@Composable
private fun OverviewLine(
    glyph: Glyph,
    name: String,
    total: Int?,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(11.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        Modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .heightIn(min = 35.dp),
) {
    FactLabel(glyph, name, showsName = false)
    Box(Modifier.weight(1f)) { content() }
    if (total != null) {
        Text(
            total.toShortCount(),
            style = OctavoTheme.type.body.copy(fontSize = 12.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = "$name $total" },
        )
    }
}

@Composable
private fun CommitLine(
    commit: LatestCommit,
    checks: CheckSummary?,
    total: Int?,
    now: Instant,
    onClick: () -> Unit,
) = OverviewLine(Glyph.History, "Commits", total, onClick) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Strong(commit.title)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            AuthorMark(commit.author, Modifier.weight(1f, fill = false))
            Time(commit.committedAt, now)
            // 後から読むため、ほかの項目を動かさないように、最後に置く
            if (checks != null && !checks.isEmpty) ChecksIcon(checks)
        }
    }
}

/** 既定のブランチの名前。押すと、すべてのブランチを見せる */
@Composable
private fun BranchLine(
    root: CodePlace,
    total: Int?,
    onClick: () -> Unit,
) = OverviewLine(Glyph.Branch, "Branches", total, onClick) { Strong(root.revision.orEmpty()) }

@Composable
private fun ReleaseLine(
    release: LatestRelease,
    total: Int?,
    now: Instant,
    onClick: () -> Unit,
) = OverviewLine(Glyph.Tag, "Releases", total, onClick) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Strong(release.ref.tag, Modifier.weight(1f, fill = false))
        release.publishedAt?.let { Time(it, now) }
    }
}

@Composable
private fun Strong(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

@Composable
private fun Time(
    time: Instant,
    now: Instant,
) = Text(
    time.toAgoText(now, LocalDatePattern.current),
    style = OctavoTheme.type.meta,
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
)

/** 割合を帯の長さで見せ、その下に名前を並べる */
@Composable
private fun LanguagesLine(languages: List<LanguageShare>) =
    OverviewLine(Glyph.Code, "Languages", total = null, onClick = null) {
        val colors = OctavoTheme.colors
        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 9.dp)) {
            Row(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)) {
                for ((language, permille) in languages) {
                    val color = language.color?.solid ?: colors.subtle
                    Box(Modifier.weight(permille.toFloat()).fillMaxHeight().background(color))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (share in languages) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        LanguageMark(share.language)
                        Text(share.text, style = OctavoTheme.type.meta, color = colors.faint, maxLines = 1)
                    }
                }
            }
        }
    }

/** 文字を大きくした端末などで、幅に収まらない人は省く */
@Composable
private fun ContributorsLine(people: List<Actor>) =
    OverviewLine(Glyph.People, "Contributors", total = null, onClick = null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            maxLines = 1,
            modifier = Modifier.padding(vertical = 5.dp),
        ) {
            people.forEach { Avatar(it, Modifier.opensPage(it), size = 26.dp) }
        }
    }

@Composable
private fun LicenseLine(
    license: License,
    onClick: () -> Unit,
) = OverviewLine(Glyph.Scales, "License", total = null, onClick) {
    Text(license.name, style = OctavoTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
