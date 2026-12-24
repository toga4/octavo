package dev.clomie.octavo.feature.pulls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullsRoute(
    viewModel: PullsViewModel,
    onOpenPull: (PullRequestRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PullsScreen(state, { viewModel.refresh(byUser = true) }, onOpenPull, onOpenSettings, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullsScreen(
    state: PullsState,
    onRefresh: () -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    var tab by rememberSaveable { mutableStateOf(PullsTab.Mine) }
    // 種類を切り替えて戻ったときに、見ていた位置を保つ
    val listStates = PullsTab.entries.associateWith { rememberLazyListState() }
    Column(modifier.fillMaxSize()) {
        Header(
            tab = tab,
            lists = state.lists,
            onSelect = { tab = it },
            onOpenSettings = onOpenSettings,
            modifier =
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.error != null) ErrorRow(state.error, onRefresh)
        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            LazyColumn(
                state = listStates.getValue(tab),
                contentPadding = navigationBarPadding(),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.lists?.of(tab).orEmpty(), key = { it.id }) { item ->
                    PullRow(
                        item = item,
                        status = state.statuses[item.id],
                        showAuthor = tab == PullsTab.Requested,
                        now = now,
                        onClick = { onOpenPull(item.ref) },
                    )
                }
            }
        }
    }
}

enum class PullsTab(
    val label: String,
) {
    Mine("自分の PR"),
    Requested("レビュー依頼"),
}

private fun PullLists.of(tab: PullsTab) =
    when (tab) {
        PullsTab.Mine -> mine
        PullsTab.Requested -> requested
    }

@Composable
private fun navigationBarPadding(): PaddingValues =
    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()

@Composable
private fun Header(
    tab: PullsTab,
    lists: PullLists?,
    onSelect: (PullsTab) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
    ) {
        Logo(20.dp)
        Row(Modifier.weight(1f).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            PullsTab.entries.forEach { entry ->
                val selected = entry == tab
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .height(42.dp)
                            .selectable(selected, role = Role.Tab) { onSelect(entry) }
                            .drawBehind {
                                if (selected) {
                                    val thickness = 2.dp.toPx()
                                    drawRect(
                                        colors.text,
                                        topLeft = Offset(0f, size.height - thickness),
                                        size = Size(size.width, thickness),
                                    )
                                }
                            },
                ) {
                    Text(
                        buildAnnotatedString {
                            append(entry.label)
                            withStyle(SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)) {
                                lists?.of(entry)?.let { append(" ${it.size}") }
                            }
                        },
                        style = OctavoTheme.type.label.copy(fontSize = 13.sp),
                        color = if (selected) colors.text else colors.subtle,
                    )
                }
            }
        }
        GlyphButton(Glyph.Settings, "設定", onOpenSettings)
    }
}

@Composable
private fun ErrorRow(
    message: String,
    onRetry: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colors.removedBackground)
                .clickable(onClickLabel = "もう一度", role = Role.Button, onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Text(message, style = OctavoTheme.type.body, color = colors.removed, modifier = Modifier.weight(1f))
        GlyphIcon(Glyph.Reload, contentDescription = null, tint = colors.removed)
    }
}
