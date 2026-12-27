package dev.clomie.octavo.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.platform.SharedLink

/** 利用者のフォロワーとフォロー中の人か、organization のメンバー */
@Composable
fun PeopleRoute(
    login: String,
    /** 初めに見せる集まり */
    group: PeopleGroup,
    viewModel: @Composable (PeopleGroup) -> PeopleViewModel,
    onBack: () -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) = PeopleScreen(login, group, onBack, onShare, modifier) { shown ->
    val people = viewModel(shown)
    val state by people.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { people.refresh(byUser = false) }
    PeopleList(state, onRefresh = { people.refresh(byUser = true) }, people::readMore)
}

/** 見出しとタブ。選んだ集まりの一覧を [content] で描く */
@Composable
fun PeopleScreen(
    login: String,
    group: PeopleGroup,
    onBack: () -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PeopleGroup) -> Unit,
) {
    val groups = remember(group) { group.shownTogether }
    val tabs = rememberTabPagerState(groups, group)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
            Text(
                login,
                style = OctavoTheme.type.heading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ShareButton(SharedLink(tabs.selected.urlOf(login), "$login: ${tabs.selected.label}"), onShare)
        }
        TabStrip(
            tabs = groups.map { TabItem(it, it.label, count = null) },
            state = tabs,
            modifier = Modifier.padding(horizontal = ScreenEdge),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        TabPager(tabs, Modifier.weight(1f)) { content(it) }
    }
}

@Composable
internal fun PeopleList(
    state: PeopleUiState,
    onRefresh: () -> Unit,
    onReadMore: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize()) {
            val list = state.list
            if (list != null) {
                items(list.items, key = { it.actor.name }) { person ->
                    Column {
                        PersonRow(person)
                        HorizontalDivider(color = OctavoTheme.colors.line)
                    }
                }
                moreRow(list, onReadMore)
                if (list.items.isEmpty()) item { EmptyNotice(Glyph.People, "No people") }
            }
        }
    }
}

/** 同じ画面に並べるタブ */
private val PeopleGroup.shownTogether: List<PeopleGroup>
    get() =
        when (this) {
            PeopleGroup.Followers, PeopleGroup.Following -> listOf(PeopleGroup.Followers, PeopleGroup.Following)
            PeopleGroup.Members -> listOf(PeopleGroup.Members)
        }

/** 押すと、その人のページを開く */
@Composable
private fun PersonRow(person: PersonItem) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        modifier =
            Modifier
                .opensPage(person.actor)
                .fillMaxWidth()
                .padding(horizontal = ScreenEdge, vertical = 8.dp),
    ) {
        Avatar(person.actor, size = 34.dp)
        Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    person.name ?: person.actor.name,
                    style = OctavoTheme.type.item,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (person.name != null) {
                    Text(person.actor.name, style = OctavoTheme.type.meta, color = colors.subtle, maxLines = 1)
                }
            }
            person.bio?.let {
                Text(
                    it,
                    style = OctavoTheme.type.meta,
                    color = colors.subtle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (person.isFollowed) {
            GlyphIcon(
                Glyph.Following,
                "Following",
                Modifier.align(Alignment.CenterVertically),
                size = 16.dp,
                tint = colors.added,
            )
        }
    }
}
