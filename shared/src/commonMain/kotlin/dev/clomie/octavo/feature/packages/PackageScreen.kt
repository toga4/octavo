package dev.clomie.octavo.feature.packages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.CopyButton
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.FactLabel
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactValue
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.StateMark
import dev.clomie.octavo.core.listing.SubtleText
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.text.takeWhole
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PackageRoute(
    viewModel: PackageViewModel,
    onBack: () -> Unit,
    onOpenRepository: (RepositoryRef) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PackageScreen(
        state,
        viewModel::showUntagged,
        onRefresh = { viewModel.refresh(byUser = true) },
        viewModel::readMore,
        onBack,
        onOpenRepository,
        onCopy,
        onShare,
        modifier,
    )
}

/** 1 つの Package。入れるコマンドと、版の一覧を見せる */
@Composable
fun PackageScreen(
    state: PackageUiState,
    onChangeVersions: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onReadMore: () -> Unit,
    onBack: () -> Unit,
    onOpenRepository: (RepositoryRef) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = Column(modifier.fillMaxSize().safeDrawingPadding()) {
    val item = state.item
    val versions = state.shown
    NamedBar(state.ref.name, onBack, note = state.ref.type.label) {
        if (item != null) ShareButton(SharedLink(item.url, item.ref.name), onShare)
    }
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    val isLoading = state.progress.isLoading || (versions == null && state.progress.error == null)
    RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (item != null) {
                item(key = "facts") {
                    PackageFacts(item, versions?.items?.firstOrNull(), onOpenRepository, onCopy)
                }
            }
            if (item == null || versions == null) return@LazyColumn
            if (state.hasTags) item(key = "bar") { TagBar(state.showsUntagged, onChangeVersions) }
            items(versions.items, key = { it.id }) { version ->
                Column {
                    HorizontalDivider(color = OctavoTheme.colors.line)
                    VersionRow(version, state.hasTags, item.ref.installCommand(version), now, onCopy)
                }
            }
            moreRow(versions, onReadMore)
            if (versions.items.isEmpty() && versions.nextPage == null) {
                val isFiltered = state.versions?.items?.isNotEmpty() == true
                item(key = "empty") { EmptyNotice(Glyph.Tag, if (isFiltered) "No tagged versions" else "No versions") }
            }
        }
    }
}

/** [newest] を入れるコマンドと、つながるリポジトリ */
@Composable
private fun PackageFacts(
    item: PackageItem,
    newest: PackageVersion?,
    onOpenRepository: (RepositoryRef) -> Unit,
    onCopy: (String) -> Unit,
) {
    val command = newest?.let(item.ref::installCommand)
    FactPanel {
        item.repository?.let { repository ->
            FactLine(
                Glyph.Repository,
                "Repository",
                Modifier.clickable(role = Role.Button) { onOpenRepository(repository) },
            ) { FactValue("$repository") }
        }
        FactLine(if (item.visibility == PackageVisibility.Public) Glyph.Eye else Glyph.Lock, "Visibility") {
            FactValue(item.visibility.label)
        }
        if (command != null) {
            FactLine(Glyph.Download, "Install") {
                Text(command, Modifier.weight(1f).padding(vertical = 6.dp), style = OctavoTheme.type.code(12.sp))
                CopyButton(command, onCopy, name = "Copy install command")
            }
        }
    }
}

@Composable
private fun FactLine(
    glyph: Glyph,
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(11.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth().heightIn(min = 35.dp),
) {
    FactLabel(glyph, name, showsName = false)
    content()
}

@Composable
private fun TagBar(
    showsUntagged: Boolean,
    onChange: (Boolean) -> Unit,
) = ListBar {
    FilterBar {
        MenuFilter(
            showsUntagged,
            default = false,
            listOf(MenuChoice(false, "Tagged"), MenuChoice(true, "All versions")),
            name = "Versions",
            onChange = onChange,
            defaultLabel = "Tagged",
        )
    }
}

@Composable
private fun VersionRow(
    version: PackageVersion,
    /** container の版である */
    hasTags: Boolean,
    command: String?,
    now: Instant,
    onCopy: (String) -> Unit,
) {
    val copy = @Composable { command?.let { CopyButton(it, onCopy, name = "Copy install command") } ?: Unit }
    ListRow(
        version.createdAt,
        now,
        onClick = null,
        icon = { StateMark(StateLook("Version", Glyph.Tag, OctavoTheme.colors.subtle)) },
        title = {
            Text(version.tags.joinToString().ifEmpty { version.shortName }, style = OctavoTheme.type.item)
        },
        end = copy.takeIf { command != null },
    ) {
        SubtleText(
            when {
                version.tags.isNotEmpty() -> version.shortName
                hasTags -> "Untagged"
                else -> "Published"
            },
        )
    }
}

/** digest は長いため、GitHub の Web がコミットを見せるときと同じように、初めの部分だけを見せる */
private val PackageVersion.shortName: String
    get() = if (name.startsWith(DIGEST)) name.takeWhole(DIGEST.length + DIGEST_LENGTH) else name

private const val DIGEST = "sha256:"
private const val DIGEST_LENGTH = 12
