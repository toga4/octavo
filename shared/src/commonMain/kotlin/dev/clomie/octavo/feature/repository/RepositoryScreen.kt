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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.BrowserNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.rememberTabFinds
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.platform.SharedLink

/** リポジトリの中のタブ。できたものだけを並べる */
enum class RepositoryTab(
    internal val label: String,
    /** GitHub の Web で同じ内容を見せる場所 */
    private val path: String,
) {
    Overview("Overview", ""),
    Code("Code", "tree/HEAD"),
    Issues("Issues", "issues"),
    Pulls("PRs", "pulls"),
    Actions("Actions", "actions"),
    Releases("Releases", "releases"),

    /** ここから下は、使うリポジトリだけに並べる。見出しを読んだ後に足しても、見ているタブの位置が変わらないように、右に置く */
    Discussions("Discussions", "discussions"),
    Projects("Projects", "projects"),
    ;

    internal fun urlIn(repository: RepositoryRef) = "https://github.com/$repository/$path".removeSuffix("/")
}

@Composable
fun RepositoryRoute(
    viewModel: RepositoryViewModel,
    /** 初めに見せるタブ */
    tab: RepositoryTab,
    onBack: () -> Unit,
    onSearch: (RepositoryTab) -> Unit,
    onShare: (SharedLink) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (RepositoryTab, RepositoryHead?, holdFind: @Composable (FindControl) -> Unit) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    RepositoryScreen(
        state,
        onRetry = viewModel::refresh,
        viewModel::togglePin,
        onBack,
        onSearch,
        onShare,
        onOpenInBrowser,
        modifier,
        tab,
        content,
    )
}

/**
 * リポジトリの見出しとタブ。選んだタブの中身を [content] で描く。見出しをまだ読んでいなければ、null を渡す。
 *
 * 中身が `holdFind` で探す操作を渡すと、探している間は、上のバーを検索欄に替える。
 */
@Composable
fun RepositoryScreen(
    state: RepositoryUiState,
    onRetry: () -> Unit,
    onTogglePin: () -> Unit,
    onBack: () -> Unit,
    onSearch: (RepositoryTab) -> Unit,
    onShare: (SharedLink) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 初めに見せるタブ */
    initialTab: RepositoryTab = RepositoryTab.Overview,
    content: @Composable (RepositoryTab, RepositoryHead?, holdFind: @Composable (FindControl) -> Unit) -> Unit,
) {
    val shown = rememberShownTabs(state.head, initialTab)
    val tabs = rememberTabPagerState(shown, initialTab)
    val finds = rememberTabFinds(tabs)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        val find = finds.current?.takeIf { it.finding.isOpen }
        if (find != null) {
            FindBar(find)
        } else {
            Bar(state, tabs.selected, onTogglePin, onBack, onSearch, onShare)
        }
        if (state.isMissing) {
            // GitHub の案内のページは、URL だけではリポジトリと見分けられない
            BrowserNotice("No repository with this name", { onOpenInBrowser(tabs.selected.urlIn(state.ref)) })
            return@Column
        }
        TabStrip(
            tabs = shown.map { TabItem(it, it.label, state.head?.count(it), reservesCount = it in CountedTabs) },
            state = tabs,
            modifier = Modifier.padding(horizontal = ScreenEdge),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRetry) }
        TabPager(tabs, Modifier.weight(1f)) { tab -> content(tab, state.head) { finds.Hold(tab, it) } }
    }
}

/**
 * 並べるタブ。使うかを見出しで知るタブは、足したときに見ているタブがずれないように、足した順に右端へ並べる。
 *
 * 画面を作り直したときに、見出しを読み終える前でも、選んでいたタブへ戻れるように、足したタブを残す。
 */
@Composable
private fun rememberShownTabs(
    head: RepositoryHead?,
    initialTab: RepositoryTab,
): List<RepositoryTab> {
    var added by rememberSaveable { mutableStateOf(listOf(initialTab).filter { it in OptionalTabs }) }
    LaunchedEffect(head) { added = (added + OptionalTabs.filter { head?.uses(it) == true }).distinct() }
    return remember(added) { RepositoryTab.entries - OptionalTabs + added }
}

/** 初めから並べ、数を後から見せるもの */
private val CountedTabs = setOf(RepositoryTab.Issues, RepositoryTab.Pulls)

/** リポジトリによって、使わないことがあるもの */
private val OptionalTabs = setOf(RepositoryTab.Discussions, RepositoryTab.Projects)

private fun RepositoryHead.uses(tab: RepositoryTab) =
    if (tab == RepositoryTab.Projects) hasProjects else discussions != null

/** 名前と、リポジトリの全体でできる操作 */
@Composable
private fun Bar(
    state: RepositoryUiState,
    tab: RepositoryTab,
    onTogglePin: () -> Unit,
    onBack: () -> Unit,
    onSearch: (RepositoryTab) -> Unit,
    onShare: (SharedLink) -> Unit,
) = TopBar(
    onBack,
    buttons = {
        GlyphButton(Glyph.Search, "Search in repository", onClick = { onSearch(tab) })
        if (state.head != null) {
            GlyphButton(
                Glyph.Pin,
                if (state.isPinned) "Unpin" else "Pin to top",
                onTogglePin,
                isFilled = state.isPinned,
            )
        }
        ShareButton(SharedLink(tab.urlIn(state.ref), "${state.ref}"), onShare)
    },
) { Name(state) }

/** タブに添える、開いているものの数 */
private fun RepositoryHead.count(tab: RepositoryTab): Int? =
    when (tab) {
        RepositoryTab.Issues -> issues

        RepositoryTab.Pulls -> pulls

        RepositoryTab.Discussions -> discussions

        RepositoryTab.Overview, RepositoryTab.Code, RepositoryTab.Actions, RepositoryTab.Releases,
        RepositoryTab.Projects,
        -> null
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
