package dev.clomie.octavo.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.text.toShortCount

/** 名前・状態・紹介・つながる人の数・所属 */
@Composable
internal fun ProfileHeading(
    profile: Profile,
    email: String?,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val about = profile.about
    Column(modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile.actor, size = 58.dp)
            Column(Modifier.weight(1f)) { Names(profile) }
        }
        about.status?.let { Status(it, actions) }
        if (about.bio.isNotEmpty()) MarkdownView(about.bio, actions, Modifier.padding(top = 10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            if (about.company.isNotEmpty()) Fact(Glyph.Building) { MarkdownView(about.company, actions) }
            about.location?.let { Fact(Glyph.Place) { FactText(it) } }
            email?.let { LinkFact(ProfileLink.mail(it)) }
            about.links.forEach { LinkFact(it) }
            CrowdFact(profile.actor.name, profile.crowd)
        }
        if (profile.organizations.isNotEmpty()) Organizations(profile.organizations)
    }
}

@Composable
private fun ColumnScope.Names(profile: Profile) {
    val colors = OctavoTheme.colors
    val login = profile.actor.name
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(profile.name ?: login, style = OctavoTheme.type.title, modifier = Modifier.weight(1f, fill = false))
        if (profile.isFollowed) GlyphIcon(Glyph.Following, "フォローしている", size = 16.dp, tint = colors.added)
        if (profile.about.isVerified) {
            GlyphIcon(Glyph.Passed, "GitHub が確かめた organization", size = 16.dp, tint = colors.added)
        }
    }
    val details = listOfNotNull(login.takeIf { profile.name != null }, profile.about.pronouns)
    if (details.isNotEmpty()) {
        Text(details.joinToString(" · "), style = OctavoTheme.type.body, color = colors.subtle)
    }
}

/** 今の状態。返事が遅くなることを伝えているときは、色を変える */
@Composable
private fun Status(
    status: ProfileStatus,
    actions: MarkdownActions,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surface)
                .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        if (status.emoji.isNotEmpty()) MarkdownView(status.emoji, actions)
        val message = status.message ?: if (status.isBusy) "取り込み中" else null
        message?.let {
            Text(it, style = OctavoTheme.type.body, color = if (status.isBusy) colors.warning else colors.text)
        }
    }
}

@Composable
private fun LinkFact(link: ProfileLink) {
    val uriHandler = LocalUriHandler.current
    val glyph = if (link.isMail) Glyph.Mail else Glyph.Link
    Fact(glyph, Modifier.clickable(role = Role.Button) { uriHandler.openUri(link.url) }) { FactText(link.text) }
}

@Composable
private fun Fact(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.heightIn(min = 30.dp),
) {
    GlyphIcon(glyph, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
    content()
}

@Composable
private fun FactText(text: String) =
    Text(text, style = OctavoTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** つながる人の数。押すと、その人の一覧を開く */
@Composable
private fun CrowdFact(
    login: String,
    crowd: Crowd,
) = Fact(Glyph.People) {
    val uriHandler = LocalUriHandler.current
    for ((group, count) in crowd.counts()) {
        Text(
            "${group.label} ${count.toShortCount()}",
            style = OctavoTheme.type.body,
            modifier =
                Modifier
                    .clickable(onClickLabel = "一覧を見る", role = Role.Button) { uriHandler.openUri(group.urlOf(login)) }
                    .heightIn(min = 30.dp)
                    .wrapContentHeight()
                    .padding(end = 6.dp),
        )
    }
}

private fun Crowd.counts(): List<Pair<PeopleGroup, Int>> =
    when (this) {
        is Crowd.Follows -> listOf(PeopleGroup.Followers to followers, PeopleGroup.Following to following)
        is Crowd.Members -> listOf(PeopleGroup.Members to count)
    }

@Composable
private fun Organizations(organizations: List<Actor>) =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp),
    ) {
        organizations.forEach { Avatar(it, Modifier.opensPage(it), size = 28.dp) }
    }
