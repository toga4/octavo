package dev.clomie.octavo.feature.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.ReadmeSection
import dev.clomie.octavo.core.design.BrowserNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.repository.RepositorySummaryRow
import kotlin.time.Clock
import kotlin.time.Instant

/** 最初の画面に置く自分のページでは [onBack] を null に、ほかの人のページでは [onOpenSettings] を null にする */
@Composable
fun ProfileRoute(
    viewModel: ProfileViewModel,
    /** 利用者の活動を持つ ViewModel。organization のページでは作らない */
    activityViewModel: @Composable (login: String) -> ActivityViewModel,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** 初めに見せるタブ */
    tab: ProfileTab = ProfileTab.Overview,
    content: @Composable (ProfileTab, Profile) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activityOwner =
        state.profile
            ?.takeIf { !it.isOrganization }
            ?.actor
            ?.name
    val activity = activityOwner?.let { activityViewModel(it) }
    val activityState = activity?.state?.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    if (activity != null) LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { activity.refresh() }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    ProfileScreen(
        state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
            activity?.refresh()
        },
        viewModel::setFollowed,
        onBack,
        onOpenSettings,
        onOpenRepository,
        onOpenInBrowser,
        onShare,
        actions,
        modifier,
        activityState?.value,
        onActivity = { activity?.perform(it) },
        tab,
        content = content,
    )
}

/** 利用者か organization のページ。概要の隣のタブの中身は、[content] で描く */
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onRefresh: () -> Unit,
    onFollow: (Boolean) -> Unit,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    /** 概要の終わりに続ける活動。organization では null */
    activity: ActivityUiState? = null,
    onActivity: (ActivityAction) -> Unit = {},
    /** 初めに見せるタブ */
    initialTab: ProfileTab = ProfileTab.Overview,
    now: Instant = Clock.System.now(),
    content: @Composable (ProfileTab, Profile) -> Unit,
) {
    val profile = state.profile
    val overview = @Composable {
        Overview(state, onRefresh, onFollow, onOpenRepository, onOpenInBrowser, actions, now) {
            if (activity != null) activity(activity, onActivity, onRetry = onRefresh)
        }
    }
    Column(modifier.fillMaxSize()) {
        if (profile == null) {
            // どのタブがあるかは、利用者か organization かが分かるまで決まらない
            TopBar(state, initialTab, onBack, onOpenSettings, onShare)
            HorizontalDivider(color = OctavoTheme.colors.line)
            overview()
        } else {
            val tabs =
                rememberTabPagerState(profile.tabs, initialTab.takeIf { it in profile.tabs } ?: ProfileTab.Overview)
            TopBar(state, tabs.selected, onBack, onOpenSettings, onShare)
            TabStrip(
                tabs = profile.tabs.map { TabItem(it, it.label, profile.count(it)) },
                state = tabs,
                modifier = Modifier.padding(horizontal = ScreenEdge),
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
            TabPager(tabs, Modifier.weight(1f)) { tab ->
                if (tab == ProfileTab.Overview) overview() else content(tab, profile)
            }
        }
    }
}

@Composable
private fun Overview(
    state: ProfileUiState,
    onRefresh: () -> Unit,
    onFollow: (Boolean) -> Unit,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    /** 固定したものの下に続ける */
    rest: LazyListScope.() -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (state.isMissing) {
                    // GitHub の案内のページは、URL だけでは利用者と見分けられない
                    item(key = "missing") {
                        BrowserNotice(
                            "No user or organization with this name",
                            { state.url(ProfileTab.Overview)?.let(onOpenInBrowser) },
                        )
                    }
                }
                state.profile?.let { profile ->
                    item(key = "heading") {
                        ProfileHeading(profile, state.email, actions) {
                            if (!profile.isViewer) {
                                FollowButton(profile.isFollowed, enabled = !state.progress.isChanging, onFollow)
                            }
                        }
                    }
                    state.readme?.let { readme ->
                        item(key = "readme") {
                            ReadmeSection(
                                readme.document,
                                readme.label,
                                onOpen = { uriHandler.openUri(readme.url) },
                                actions,
                            )
                        }
                    }
                    showcase(profile, onOpenRepository, onOpenInBrowser, now)
                    rest()
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    state: ProfileUiState,
    tab: ProfileTab,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onShare: (SharedLink) -> Unit,
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(start = if (onBack == null) ScreenEdge else 0.dp, end = 4.dp).heightIn(min = 40.dp),
) {
    if (onBack != null) GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
    Text(
        state.login.orEmpty(),
        style = OctavoTheme.type.heading,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    state.url(tab)?.let { url ->
        ShareButton(SharedLink(url, state.login.orEmpty()), onShare)
    }
    if (onOpenSettings != null) GlyphButton(Glyph.Settings, "Settings", onOpenSettings)
}

/** 固定したものか、よく見られるリポジトリ */
private fun LazyListScope.showcase(
    profile: Profile,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) {
    val (isPinned, items) = profile.showcase
    if (items.isEmpty()) return
    item(key = "showcase") { ListHeading(if (isPinned) "Pinned" else "Popular repositories", items.size) }
    items(items) { item ->
        Column {
            when (item) {
                is ShowcaseItem.Repository -> {
                    val ref = item.summary.ref
                    RepositorySummaryRow(item.summary, profile.actor.name, now, onClick = { onOpenRepository(ref) })
                }

                is ShowcaseItem.Gist -> {
                    GistRow(item, now, onClick = { onOpenInBrowser(item.url) })
                }
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}
