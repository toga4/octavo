package dev.clomie.octavo.feature.repository

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.github.RepositoryRef

/** リポジトリの中のタブ。できたものだけを並べる */
enum class RepositoryTab(
    internal val label: String,
    /** GitHub の Web で同じ内容を見せる場所 */
    private val path: String,
) {
    Code("コード", ""),
    Issues("Issue", "issues"),
    Pulls("PR", "pulls"),
    Actions("Actions", "actions"),
    Releases("Releases", "releases"),
    ;

    internal fun urlIn(repository: RepositoryRef) = "https://github.com/$repository/$path".removeSuffix("/")
}

@Composable
fun RepositoryRoute(
    viewModel: RepositoryViewModel,
    /** 初めに見せるタブ */
    tab: RepositoryTab,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (RepositoryTab, RepositoryHead?) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    RepositoryScreen(
        state,
        onRetry = viewModel::refresh,
        viewModel::togglePin,
        onBack,
        onOpenInBrowser,
        modifier,
        tab,
        content,
    )
}

/** リポジトリの見出しとタブ。選んだタブの中身を [content] で描く。見出しをまだ読んでいなければ、null を渡す */
@Composable
fun RepositoryScreen(
    state: RepositoryUiState,
    onRetry: () -> Unit,
    onTogglePin: () -> Unit,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 初めに見せるタブ */
    initialTab: RepositoryTab = RepositoryTab.Code,
    content: @Composable (RepositoryTab, RepositoryHead?) -> Unit,
) {
    val tabs = rememberTabPagerState(RepositoryTab.entries, initialTab)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
            Name(state, Modifier.weight(1f))
            if (state.head != null) {
                GlyphButton(
                    Glyph.Star,
                    if (state.isPinned) "一覧の上に固定するのをやめる" else "一覧の上に固定する",
                    onTogglePin,
                    isFilled = state.isPinned,
                )
            }
            GlyphButton(
                Glyph.External,
                "ブラウザで開く",
                onClick = { onOpenInBrowser(tabs.selected.urlIn(state.ref)) },
                glyphSize = 17.dp,
            )
        }
        TabStrip(
            tabs = RepositoryTab.entries.map { TabItem(it, it.label, count = null) },
            state = tabs,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRetry) }
        TabPager(tabs, Modifier.weight(1f)) { content(it, state.head) }
    }
}

/** 持ち主を押すと、そのページを開く */
@Composable
private fun Name(
    state: RepositoryUiState,
    modifier: Modifier = Modifier,
) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.opensPage(state.owner).heightIn(min = 40.dp),
    ) {
        Avatar(state.owner)
        Text(
            "${state.ref.owner}/",
            style = OctavoTheme.type.heading.copy(fontWeight = FontWeight.Normal),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
        )
    }
    Text(
        state.ref.name,
        style = OctavoTheme.type.heading,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
    )
}
