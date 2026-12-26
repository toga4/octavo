package dev.clomie.octavo.feature.recheck

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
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
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.notes.toMessage
import dev.clomie.octavo.core.time.toShortText
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun RecheckRoute(
    viewModel: RecheckViewModel,
    onBack: () -> Unit,
    onOpenCommit: (sha: String, target: DiffPosition?) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    initialTab: RecheckTab,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RecheckScreen(
        state = state,
        onRefresh = { viewModel.refresh(byUser = true) },
        onPerform = viewModel::perform,
        onBack = onBack,
        onOpenCommit = onOpenCommit,
        onOpenDiff = onOpenDiff,
        onCopy = onCopy,
        initialTab = initialTab,
        modifier = modifier,
    )
}

@Composable
fun RecheckScreen(
    state: RecheckUiState,
    onRefresh: () -> Unit,
    onPerform: (RecheckAction) -> Unit,
    onBack: () -> Unit,
    onOpenCommit: (sha: String, target: DiffPosition?) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    initialTab: RecheckTab,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val shown = state.isMine.tabs(initialTab)
    // 自分の PR かが分かって、タブの並びが変わったら、初めに見せるタブを選び直す
    val tabs = key(shown) { rememberTabPagerState(shown, initialTab.takeIf { it in shown } ?: shown.first()) }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Header(state, tabs, onBack)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            TabPager(tabs, Modifier.fillMaxSize()) { tab ->
                when (tab) {
                    RecheckTab.Notes -> {
                        TracedNotes(
                            state = state,
                            onOpen = { note ->
                                val to = state.destinationOf(note)
                                if (to.commit == null) onOpenDiff(to.position) else onOpenCommit(to.commit, to.position)
                            },
                            onHandAgain = { note ->
                                onCopy(listOf(state.renewed(note)).toMessage())
                                onPerform(RecheckAction.HandAgain(note))
                            },
                            onFinish = { onPerform(RecheckAction.Finish(it)) },
                        )
                    }

                    RecheckTab.Commits -> {
                        CommitList(state.commits.orEmpty(), onOpen = { onOpenCommit(it, null) }, now)
                    }
                }
            }
        }
    }
}

@Serializable
enum class RecheckTab { Notes, Commits }

/** 自分の PR でだけ、コピーしたコメントを見せる。まだ分からなければ、[initial] だけにする */
private fun Boolean?.tabs(initial: RecheckTab): List<RecheckTab> =
    when (this) {
        null -> listOf(initial)
        true -> RecheckTab.entries
        false -> listOf(RecheckTab.Commits)
    }

@Composable
private fun Header(
    state: RecheckUiState,
    tabs: TabPagerState<RecheckTab>,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        TabStrip(
            tabs =
                tabs.tabs.map { tab ->
                    when (tab) {
                        RecheckTab.Notes -> TabItem(tab, "自分のコメント", state.notes.size)
                        RecheckTab.Commits -> TabItem(tab, "コミット", state.commits?.size)
                    }
                },
            state = tabs,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${state.ref.repo} #${state.ref.number}",
            style = OctavoTheme.type.meta.copy(fontSize = 12.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CommitList(
    commits: List<Commit>,
    onOpen: (sha: String) -> Unit,
    now: Instant,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(commits, key = { it.sha }) { commit ->
            CommitRow(commit, onClick = { onOpen(commit.sha) }, now)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

@Composable
private fun CommitRow(
    commit: Commit,
    onClick: () -> Unit,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(commit.title, style = type.body.copy(fontWeight = FontWeight.Medium))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Author(commit.author, Modifier.weight(1f, fill = false))
                Text(commit.sha.shortCommit(), style = type.metaCode, color = colors.subtle, maxLines = 1)
                ChangeCount(commit.additions, commit.deletions, isMuted = true)
            }
            Text(
                (now - commit.committedAt).toShortText(),
                style = type.meta,
                color = colors.subtle,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Author(
    author: Actor,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Avatar(author, size = 15.dp)
        Text(
            author.name,
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
