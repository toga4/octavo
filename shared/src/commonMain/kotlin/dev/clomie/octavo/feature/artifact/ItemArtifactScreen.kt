package dev.clomie.octavo.feature.artifact

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.design.BrowserNotice
import dev.clomie.octavo.core.design.ErrorRow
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
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.MarkdownView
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
        modifier,
    )
}

/** Issue か PR に添えた、1 つの文書 */
@Composable
fun ItemArtifactScreen(
    state: ItemArtifactUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val loaded = state.loaded
    val search =
        rememberMarkdownSearch(
            listOf(FindableItem("body", listOf(loaded?.blocks.orEmpty()))),
            "Find in artifact",
            actions,
        )
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Bar(state, search, onBack, onShare)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading && !state.showsOnlyName, onRefresh, Modifier.weight(1f)) {
            if (loaded == null) {
                KnownTitle(state.name, state.progress.isLoading)
            } else {
                Content(loaded, search, onOpenInBrowser, now)
            }
            if (search.isOpen) FindMover(search.control)
        }
    }
}

@Composable
private fun Bar(
    state: ItemArtifactUiState,
    search: MarkdownSearch,
    onBack: () -> Unit,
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
            if (state.loaded?.blocks?.isNotEmpty() == true) FindButton(search.control)
            ShareButton(SharedLink(state.ref.url, state.name ?: "${item.repository} #${item.number}"), onShare)
        },
    ) { PlaceText("${item.repository} #${item.number}") }
}

@Composable
private fun Content(
    loaded: LoadedArtifact,
    search: MarkdownSearch,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) {
    val artifact = loaded.artifact
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ScreenEdge)
            .padding(bottom = if (search.isOpen) FindMoverSpace else 12.dp),
    ) {
        ScreenTitle(artifact.name)
        IdentityLine(artifact.editor, artifact.updatedAt, now) {}
        when (val kind = artifact.kind) {
            ItemArtifact.Kind.Document -> {
                MarkdownView(loaded.blocks, search.actions, Modifier.padding(top = 10.dp))
            }

            is ItemArtifact.Kind.Link -> {
                BrowserNotice(kind.url, onOpenInBrowser = { onOpenInBrowser(kind.url) })
            }

            ItemArtifact.Kind.Page, ItemArtifact.Kind.Other -> {
                BrowserNotice("Can't show this artifact", onOpenInBrowser = { onOpenInBrowser(artifact.ref.url) })
            }
        }
    }
}
