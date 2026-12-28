package dev.clomie.octavo.feature.artifact

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.artifact.PageRenderer
import dev.clomie.octavo.core.design.BrowserNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.KnownTitle
import dev.clomie.octavo.core.design.PlaceText
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.HeadingJump
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.OutlineButton
import dev.clomie.octavo.core.markdown.rememberHeadingJump
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.platform.SharedLink
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ItemArtifactRoute(
    viewModel: ItemArtifactViewModel,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    pageRenderer: PageRenderer?,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    ItemArtifactScreen(
        state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onBack,
        onOpenInBrowser,
        onShare,
        actions,
        pageRenderer,
        modifier,
    )
}

/** Issue か PR に添えた、1 つの文書かページ */
@Composable
fun ItemArtifactScreen(
    state: ItemArtifactUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    /** HTML のページを動かす部品。無ければ、ブラウザで開く */
    pageRenderer: PageRenderer?,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val loaded = state.loaded
    val document = loaded?.content as? LoadedArtifact.Content.Document
    val jump = rememberHeadingJump(urls = emptyList(), document?.blocks)
    val documentActions = remember(actions, jump) { actions.with(jump) }
    val search =
        rememberMarkdownSearch(
            listOf(FindableItem("body", listOf(document?.blocks.orEmpty()))),
            "Find in artifact",
            documentActions,
        )
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Bar(state, search, jump, onBack, onOpenInBrowser, onShare)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading && !state.showsOnlyName, onRefresh, Modifier.weight(1f)) {
            when (val content = loaded?.content) {
                null -> {
                    KnownTitle(state.name, state.progress.isLoading)
                }

                is LoadedArtifact.Content.Document -> {
                    Document(loaded.artifact, content.blocks, search, now)
                }

                is LoadedArtifact.Content.Page -> {
                    Page(
                        loaded.artifact,
                        content.html,
                        pageRenderer,
                        onOpenInBrowser,
                        now,
                    )
                }

                is LoadedArtifact.Content.Outside -> {
                    Outside(loaded.artifact, content.url, onOpenInBrowser, now)
                }
            }
            if (search.isOpen) FindMover(search.control)
        }
    }
}

@Composable
private fun Bar(
    state: ItemArtifactUiState,
    search: MarkdownSearch,
    jump: HeadingJump,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
) {
    if (search.isOpen) {
        FindBar(search.control)
        return
    }
    val item = state.ref.item
    TopBar(
        onBack,
        buttons = {
            when (state.loaded?.content) {
                is LoadedArtifact.Content.Document -> {
                    OutlineButton(jump)
                    FindButton(search.control)
                }

                // 外から読む画像や部品を使うページは、アプリの中では欠ける
                is LoadedArtifact.Content.Page -> {
                    GlyphButton(Glyph.External, "View in browser", { onOpenInBrowser(state.ref.url) })
                }

                is LoadedArtifact.Content.Outside, null -> {}
            }
            ShareButton(SharedLink(state.ref.url, state.name ?: "${item.repository} #${item.number}"), onShare)
        },
    ) { PlaceText("${item.repository} #${item.number}") }
}

@Composable
private fun Document(
    artifact: ItemArtifact,
    blocks: List<MarkdownBlock>,
    search: MarkdownSearch,
    now: Instant,
) = Column(
    Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = ScreenEdge)
        .padding(bottom = if (search.isOpen) FindMoverSpace else 12.dp),
) {
    Heading(artifact, now)
    MarkdownView(blocks, search.actions, Modifier.padding(top = 10.dp))
}

/** ページがアプリの画面に見せかけても見分けられるように、名前と書いた人を、いつもページの上に見せる */
@Composable
private fun Page(
    artifact: ItemArtifact,
    html: String,
    renderer: PageRenderer?,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) {
    var hasFailed by remember(html) { mutableStateOf(false) }
    if (renderer == null || hasFailed) {
        Outside(artifact, artifact.ref.url, onOpenInBrowser, now)
        return
    }
    Column(Modifier.fillMaxSize()) {
        Heading(artifact, now, Modifier.padding(horizontal = ScreenEdge).padding(bottom = 6.dp))
        renderer.Page(
            html,
            onOpenLink = LocalUriHandler.current::openUri,
            onFail = { hasFailed = true },
            Modifier.weight(1f).fillMaxWidth(),
        )
    }
}

@Composable
private fun Outside(
    artifact: ItemArtifact,
    url: String,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) = Column(Modifier.fillMaxSize().padding(horizontal = ScreenEdge)) {
    Heading(artifact, now)
    BrowserNotice("Can't show this artifact", onOpenInBrowser = { onOpenInBrowser(url) })
}

@Composable
private fun Heading(
    artifact: ItemArtifact,
    now: Instant,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    ScreenTitle(artifact.name)
    IdentityLine(artifact.editor, artifact.updatedAt, now) {}
}
