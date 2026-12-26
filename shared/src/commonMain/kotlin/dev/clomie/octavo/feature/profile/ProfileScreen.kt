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
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.repository.RepositorySummaryRow
import kotlin.time.Clock
import kotlin.time.Instant

/** 最初の画面に置く自分のページでは [onBack] を null に、ほかの人のページでは [onOpenSettings] を null にする */
@Composable
fun ProfileRoute(
    viewModel: ProfileViewModel,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    ProfileScreen(
        state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onBack,
        onOpenSettings,
        onOpenRepository,
        onOpenInBrowser,
        actions,
        modifier,
    )
}

/** 利用者か organization のページ */
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenRepository: (RepositoryRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val uriHandler = LocalUriHandler.current
    Column(modifier.fillMaxSize()) {
        TopBar(state, onBack, onOpenSettings, onOpenInBrowser)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (state.isMissing) {
                    // GitHub の案内のページは、URL だけでは利用者と見分けられない
                    item(key = "missing") {
                        BrowserNotice("この名前の利用者も organization も無い", { state.url?.let(onOpenInBrowser) })
                    }
                }
                state.profile?.let { profile ->
                    item(key = "heading") { ProfileHeading(profile, state.email, actions) }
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
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    state: ProfileUiState,
    onBack: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onOpenInBrowser: (String) -> Unit,
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(start = if (onBack == null) 14.dp else 0.dp, end = 4.dp).heightIn(min = 40.dp),
) {
    if (onBack != null) GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
    Text(
        state.login.orEmpty(),
        style = OctavoTheme.type.heading,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    state.url?.let { url ->
        GlyphButton(Glyph.External, "ブラウザで開く", { onOpenInBrowser(url) }, glyphSize = 17.dp)
    }
    if (onOpenSettings != null) GlyphButton(Glyph.Settings, "設定", onOpenSettings)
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
    item(key = "showcase") { ListHeading(if (isPinned) "固定" else "よく見られるリポジトリ", items.size) }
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
