package dev.clomie.octavo.feature.packages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.StateMark
import dev.clomie.octavo.core.listing.SubtleText
import dev.clomie.octavo.core.listing.moreRow
import kotlin.time.Clock

@Composable
fun PackagesRoute(
    viewModel: PackagesViewModel,
    onOpen: (PackageRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PackagesScreen(
        state,
        viewModel::showType,
        onRefresh = { viewModel.refresh(byUser = true) },
        viewModel::readMore,
        onOpen,
        modifier,
    )
}

/** 利用者か organization の Package の一覧を、種類ごとに見せる */
@Composable
fun PackagesScreen(
    state: PackagesUiState,
    onChangeType: (PackageType) -> Unit,
    onRefresh: () -> Unit,
    onReadMore: () -> Unit,
    onOpen: (PackageRef) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxSize()) {
    val list = state.list
    if (state.type != null) {
        ListBar {
            FilterBar {
                MenuFilter(
                    state.type,
                    default = state.types.first(),
                    state.types.map { MenuChoice(it, it.label) },
                    name = "Type",
                    onChange = onChangeType,
                    defaultLabel = state.types.first().label,
                )
            }
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    val isLoading = state.progress.isLoading || (list == null && state.progress.error == null)
    RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (list == null) return@LazyColumn
            items(list.items, key = { it.id }) { item ->
                Column {
                    PackageRow(item, onClick = { onOpen(item.ref) })
                    HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }
            moreRow(list, onReadMore)
            if (list.items.isEmpty()) item { EmptyNotice(Glyph.Package, "No packages") }
        }
    }
}

/** GitHub が返す時刻は、版を出した日ではないため見せない */
@Composable
private fun PackageRow(
    item: PackageItem,
    onClick: () -> Unit,
) = ListRow(
    time = null,
    now = Clock.System.now(),
    onClick,
    icon = { StateMark(StateLook(item.ref.type.label, Glyph.Package, OctavoTheme.colors.subtle)) },
    title = { Text(item.ref.name, style = OctavoTheme.type.item) },
) {
    if (item.visibility != PackageVisibility.Public) {
        CountMark(Glyph.Lock, item.visibility.label, item.visibility.label)
    }
    item.versionCount?.let { CountMark(Glyph.Tag, "Versions: $it", "$it") }
    item.repository?.let { SubtleText("$it", Modifier.weight(1f, fill = false)) }
}
