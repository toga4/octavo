package dev.clomie.octavo.feature.talk

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.markdown.DiagramRenderer
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun TalkRoute(
    viewModel: TalkViewModel,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    diagramRenderer: DiagramRenderer?,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, diagramRenderer) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, diagramRenderer)
        }
    TalkScreen(
        state = state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onToggleTask = viewModel::toggleTask,
        actions = actions,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TalkScreen(
    state: TalkUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onToggleTask: (Post, Int) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialTab: TalkTab = TalkTab.Unresolved,
    now: Instant = Clock.System.now(),
) {
    val tabs = rememberTabPagerState(TalkTab.entries, initialTab)
    // 種類を切り替えて戻ったときに、見ていた位置を保つ
    val listStates = TalkTab.entries.associateWith { rememberLazyListState() }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Header(state, tabs, onBack)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        PullToRefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            TabPager(tabs, Modifier.fillMaxSize()) { tab ->
                LazyColumn(
                    state = listStates.getValue(tab),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.of(tab).orEmpty(), key = { it.id }) {
                        TalkItem(it, onOpenDiff, onToggleTask, actions, now)
                    }
                }
            }
        }
    }
}

enum class TalkTab { Unresolved, All }

private fun TalkUiState.of(tab: TalkTab) =
    when (tab) {
        TalkTab.Unresolved -> unresolved
        TalkTab.All -> talks
    }

@Composable
private fun Header(
    state: TalkUiState,
    tabs: TabPagerState<TalkTab>,
    onBack: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val unresolved = state.unresolved?.size
    val tint =
        when (unresolved) {
            null -> colors.subtle
            0 -> colors.added
            else -> colors.removed
        }
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        TabStrip(
            tabs =
                listOf(
                    TabItem(TalkTab.Unresolved, "未解決", unresolved, Glyph.Talk, tint),
                    TabItem(TalkTab.All, "すべて", state.talks?.size, Glyph.Talk, colors.subtle),
                ),
            state = tabs,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${state.ref.repo} #${state.ref.number}",
            style = OctavoTheme.type.meta.copy(fontSize = 12.sp),
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TalkItem(
    talk: Talk,
    onOpenDiff: (DiffPosition) -> Unit,
    onToggleTask: (Post, Int) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    Column {
        Column(Modifier.padding(top = 9.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (talk.place != null) {
                PlaceLink(talk.place, talk.isResolved, onClick = { onOpenDiff(talk.place.position) })
            }
            talk.posts.forEach { PostItem(it, onToggleTask, actions, now) }
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}

/** コメントを付けたコード。押すと、差分のその場所を開く */
@Composable
private fun PlaceLink(
    place: TalkPlace,
    isResolved: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "差分を開く", role = Role.Button, onClick = onClick),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(
                Glyph.Talk,
                if (isResolved) "解決済み" else "未解決",
                size = 13.dp,
                tint = if (isResolved) colors.added else colors.removed,
                strokeWidth = 2.4f,
            )
            Text(place.label, style = OctavoTheme.type.label.copy(fontSize = 12.sp))
        }
        if (place.code.isNotEmpty()) CodeSnippet(place.code, place.position.side, OctavoTheme.type.code(11.sp))
    }
}

@Composable
private fun PostItem(
    post: Post,
    onToggleTask: (Post, Int) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Avatar(post.author, Modifier.padding(top = 1.dp), size = 20.dp)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(post.author.name, style = OctavoTheme.type.label, modifier = Modifier.alignByBaseline())
                Text(
                    (now - post.createdAt).toAgoText(),
                    style = OctavoTheme.type.meta,
                    color = OctavoTheme.colors.subtle,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            MarkdownView(
                post.body,
                actions,
                onToggleTask = if (post.editableBody != null) ({ onToggleTask(post, it) }) else null,
            )
        }
    }
}
