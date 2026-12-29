package dev.clomie.octavo.feature.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.ReadmeBody
import dev.clomie.octavo.core.code.ReadmeHeading
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Fact
import dev.clomie.octavo.core.design.FactText
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.ToggleChip
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.HeadingJump
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.OutlineButton
import dev.clomie.octavo.core.markdown.SearchedList
import dev.clomie.octavo.core.markdown.rememberHeadingJump
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.text.toShortCount
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun OverviewRoute(
    viewModel: OverviewViewModel,
    /** 見ている版のファイルを、その版が指すコミットで開く */
    onOpenFile: (CodePlace, commit: String) -> Unit,
    onOpenHistory: (CodePlace) -> Unit,
    onOpenBranches: () -> Unit,
    onOpenRelease: (ReleaseRef) -> Unit,
    onCopy: (String) -> Unit,
    /** README の中を探す操作を、上のバーに渡す */
    holdFind: @Composable (FindControl) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    /** README の中で、初めに見せる見出し */
    initialHeading: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    OverviewScreen(
        state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        viewModel::setStarred,
        onOpenFile,
        onOpenHistory,
        onOpenBranches,
        onOpenRelease,
        holdFind,
        actions,
        modifier,
        initialHeading,
    )
}

/** リポジトリの紹介・最近の動き・README。無いものの行は出さない */
@Composable
fun OverviewScreen(
    state: OverviewUiState,
    onRefresh: () -> Unit,
    onStar: (Boolean) -> Unit,
    onOpenFile: (CodePlace, commit: String) -> Unit,
    onOpenHistory: (CodePlace) -> Unit,
    onOpenBranches: () -> Unit,
    onOpenRelease: (ReleaseRef) -> Unit,
    /** README の中を探す操作を、上のバーに渡す */
    holdFind: @Composable (FindControl) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialHeading: String? = null,
    now: Instant = Clock.System.now(),
) = Column(modifier.fillMaxSize()) {
    val list = rememberLazyListState()
    val readme = state.readme
    val jump = rememberHeadingJump(state.readmeUrls, readme?.blocks, initialHeading)
    val readmeActions = remember(actions, jump) { actions.with(jump) }
    ShowReadme(jump, list)
    val search =
        rememberMarkdownSearch(
            listOfNotNull(readme?.let { FindableItem(README, listOf(it.blocks)) }),
            "Find in README",
            readmeActions,
            SearchedList(list) { README_INDEX },
        )
    if (readme != null) holdFind(search.control)
    state.error?.let { ErrorRow(it, onRefresh) }
    RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            contentPadding = PaddingValues(bottom = if (search.isOpen) FindMoverSpace else 0.dp),
        ) {
            val overview = state.overview ?: return@LazyColumn
            val latest = overview.latest
            item(key = "introduction") { Introduction(overview, onStar, actions) }
            if (latest == null) {
                item(key = "empty") { EmptyNotice(Glyph.Commit, "No commits yet") }
                return@LazyColumn
            }
            val openFile = { path: String -> onOpenFile(latest.root.at(path), latest.sha) }
            // 後から行が増えて下のものが動かないように、並べる行がそろうのを待つ
            val credits = state.shownCredits
            if (credits == null) {
                item(key = "loading") { LoadingRow() }
                return@LazyColumn
            }
            item(key = "facts") {
                OverviewFacts(
                    overview.languages,
                    latest,
                    overview.release,
                    credits,
                    state.details,
                    now,
                    onOpenHistory = { onOpenHistory(latest.root) },
                    onOpenBranches,
                    onOpenRelease,
                    openFile,
                )
            }
            if (readme != null) readme(readme, jump, search, onOpen = { openFile(readme.path) })
        }
        if (search.isOpen) FindMover(search.control)
    }
}

private fun LazyListScope.readme(
    readme: Document,
    jump: HeadingJump,
    search: MarkdownSearch,
    onOpen: () -> Unit,
) {
    // 長い README を読んでいる途中でも、探すか見出しへ移れるように、見出しを残す
    stickyHeader(key = "readme-heading") {
        ReadmeHeading(
            readme.path,
            onOpen,
            Modifier.background(OctavoTheme.colors.background).padding(top = 6.dp),
        ) {
            Row {
                OutlineButton(jump)
                if (!search.isOpen) FindButton(search.control)
            }
        }
    }
    item(key = README) { ReadmeBody(readme, search.actions) }
}

/** README の見出しへ移るときに、README が画面に無ければ、先に入れる */
@Composable
private fun ShowReadme(
    jump: HeadingJump,
    list: LazyListState,
) = LaunchedEffect(jump.isSeeking) {
    if (!jump.isSeeking) return@LaunchedEffect
    // README より上の行がそろうまで、README は一覧に無い
    val layout = snapshotFlow { list.layoutInfo }.first { it.totalItemsCount > README_INDEX }
    if (layout.visibleItemsInfo.none { it.key == README }) list.scrollToItem(README_INDEX)
}

/** 説明・種類・トピック・注目している人の数 */
@Composable
private fun Introduction(
    overview: Overview,
    onStar: (Boolean) -> Unit,
    actions: MarkdownActions,
) {
    val about = overview.about
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(start = ScreenEdge, top = 12.dp, end = ScreenEdge, bottom = 6.dp),
    ) {
        if (about.description.isNotEmpty()) MarkdownView(about.description, actions)
        if (about.hasFacts) AboutFacts(about)
        if (about.topics.isNotEmpty()) Topics(about.topics)
        AttentionLine(overview.attention, onStar)
    }
}

private val About.hasFacts: Boolean
    get() = site != null || traits.isPrivate || traits.isArchived || traits.isFork

@Composable
private fun AboutFacts(about: About) {
    val uriHandler = LocalUriHandler.current
    val open = { url: String -> Modifier.clickable(role = Role.Button) { uriHandler.openUri(url) } }
    val traits = about.traits
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (traits.isPrivate) Fact(Glyph.Lock) { FactText("Private") }
        if (traits.isArchived) Fact(Glyph.Package) { FactText("Archived") }
        if (traits.isFork) {
            val source = traits.source
            Fact(Glyph.Fork, if (source == null) Modifier else open("https://github.com/$source")) {
                FactText(if (source == null) "Fork" else "Forked from $source")
            }
        }
        about.site?.let { Fact(Glyph.Link, open(it.url)) { FactText(it.text) } }
    }
}

@Composable
private fun Topics(topics: List<String>) =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        for (topic in topics) {
            Text(
                topic,
                style = OctavoTheme.type.meta,
                maxLines = 1,
                modifier =
                    Modifier
                        .background(OctavoTheme.colors.raised, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
    }

/** star は、押すと付け外しできる */
@Composable
private fun AttentionLine(
    attention: Attention,
    onStar: (Boolean) -> Unit,
) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    val colors = OctavoTheme.colors
    val (stars, forks) = attention.popularity
    ToggleChip(
        "Star",
        stars,
        attention.isStarred,
        onToggle = { onStar(!attention.isStarred) },
        glyph = Glyph.Star,
        glyphTint = if (attention.isStarred) colors.warning else colors.subtle,
        isGlyphFilled = attention.isStarred,
    )
    CountFact(Glyph.Fork, "Fork", forks)
    CountFact(Glyph.Eye, "watch", attention.watchers)
}

@Composable
private fun CountFact(
    glyph: Glyph,
    name: String,
    count: Int,
) = Fact(glyph, Modifier.semantics(mergeDescendants = true) { contentDescription = "$name $count" }) {
    FactText(count.toShortCount())
}

/** README の項目の key と、一覧の中での番号 */
private const val README = "readme"
private const val README_INDEX = 3
