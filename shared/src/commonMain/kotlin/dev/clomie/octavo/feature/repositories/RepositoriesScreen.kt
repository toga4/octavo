package dev.clomie.octavo.feature.repositories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchField
import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@Composable
fun RepositoriesRoute(
    viewModel: RepositoriesViewModel,
    onOpen: (RepositoryRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RepositoriesScreen(
        state,
        onRefresh = { viewModel.refresh(byUser = true) },
        viewModel::show,
        onOpen,
        onOpenSettings,
        modifier,
    )
}

/** リポジトリの一覧。固定したリポジトリを上に置き、名前で絞る */
@Composable
fun RepositoriesScreen(
    state: RepositoriesUiState,
    onRefresh: () -> Unit,
    /** 画面に見えている [RepositoryItem.id] が変わった */
    onShow: (List<String>) -> Unit,
    onOpen: (RepositoryRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val search = rememberTextFieldState()
    val (pinned, others) = state.find(search.text.toString().trim())
    val list = rememberLazyListState()
    ShownEffect(list, onShow)
    Column(modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ).fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp),
        ) {
            Logo(20.dp)
            SearchField(search, "リポジトリの名前", Modifier.weight(1f).padding(start = 14.dp))
            if (search.text.isNotEmpty()) GlyphButton(Glyph.Close, "絞り込みをやめる", onClick = search::clearText)
            GlyphButton(Glyph.Settings, "設定", onOpenSettings)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(pinned + others, key = { _, item -> item.id }) { index, item ->
                    Column {
                        RepositoryRow(
                            item,
                            state.statuses[item.id],
                            isPinned = index < pinned.size,
                            now,
                            onClick = { onOpen(item.ref) },
                        )
                        // 固定したものと残りの間は、太い線で分ける
                        val isLastPinned = index == pinned.lastIndex && others.isNotEmpty()
                        HorizontalDivider(
                            thickness = if (isLastPinned) 3.dp else 1.dp,
                            color = OctavoTheme.colors.line,
                        )
                    }
                }
            }
        }
    }
}

/** 画面に見えている行の key を [onShow] に渡す。送っている途中の行は渡さない */
@Composable
private fun ShownEffect(
    list: LazyListState,
    onShow: (List<String>) -> Unit,
) {
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { "${it.key}" } }.collectLatest { ids ->
            delay(SCROLL_PAUSE)
            currentOnShow(ids)
        }
    }
}

private val SCROLL_PAUSE = 150.milliseconds
