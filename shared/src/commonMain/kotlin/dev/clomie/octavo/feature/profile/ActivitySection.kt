package dev.clomie.octavo.feature.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.moreRow

/** 草のグラフと、月ごとの活動 */
internal fun LazyListScope.activity(
    state: ActivityUiState,
    onPerform: (ActivityAction) -> Unit,
    onRetry: () -> Unit,
) {
    val calendar = state.calendar
    item(key = "activity") {
        ListHeading("活動", calendar?.total) {
            // 年は、グラフを一度読むまで分からない
            if (state.years.isNotEmpty()) YearFilter(state, onSelect = { onPerform(ActivityAction.SelectYear(it)) })
        }
    }
    state.progress.error?.let { item(key = "activity-error") { ErrorRow(it, onRetry) } }
    if (calendar == null) {
        if (state.progress.error == null) item(key = "activity-reading") { ReadingLine() }
        return
    }
    item(key = "graph") {
        ContributionGraph(calendar, state.day, onSelect = { onPerform(ActivityAction.SelectDay(it)) })
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
    val list = state.list ?: return
    items(list.items, key = { it.month.key }) { month ->
        MonthSection(month, state.open, onToggle = { onPerform(ActivityAction.Toggle(it)) })
    }
    moreRow(list, onReadMore = { onPerform(ActivityAction.ReadMore) })
}

@Composable
private fun RowScope.YearFilter(
    state: ActivityUiState,
    onSelect: (Int?) -> Unit,
) = MenuFilter(
    state.year,
    default = null,
    listOf(MenuChoice<Int?>(null, RECENT)) + state.years.map { MenuChoice<Int?>(it, "$it 年") },
    name = "年",
    onChange = onSelect,
    modifier = Modifier.padding(end = 8.dp).align(Alignment.CenterVertically),
    defaultLabel = RECENT,
)

@Composable
private fun ReadingLine() =
    Text(
        "読み込み中",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
    )

@Composable
private fun MonthSection(
    activity: MonthActivity,
    open: Set<String>,
    onToggle: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    Column {
        Text(
            activity.month.label,
            style = OctavoTheme.type.label,
            color = colors.subtle,
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp),
        )
        for (group in activity.groups) {
            ActivityRow(startIndent = 14.dp) {
                GlyphIcon(group.kind.glyph, null, size = 14.dp, tint = colors.subtle, strokeWidth = 2.2f)
                Text(group.kind.label, style = OctavoTheme.type.label)
                Text("${group.total}", style = OctavoTheme.type.body, color = colors.subtle)
            }
            for (place in group.places) {
                val key = "${activity.month.key} ${group.kind} ${place.name}"
                val isOpen = key in open
                PlaceRow(place, isOpen, onToggle = { onToggle(key) })
                if (isOpen) PlaceItems(place)
            }
        }
        if (activity.hidden > 0) {
            ActivityRow(startIndent = 14.dp) {
                GlyphIcon(Glyph.Lock, null, size = 14.dp, tint = colors.subtle, strokeWidth = 2.2f)
                Text("読めない活動", style = OctavoTheme.type.label)
                Text("${activity.hidden}", style = OctavoTheme.type.body, color = colors.subtle)
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = colors.line)
    }
}

/** リポジトリごとの数。PR と Issue は、押すと並べて見せる。ほかの活動では、リポジトリを開く */
@Composable
private fun PlaceRow(
    place: ActivityPlace,
    isOpen: Boolean,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val uriHandler = LocalUriHandler.current
    val hasItems = place.items.isNotEmpty()
    ActivityRow(
        startIndent = 34.dp,
        Modifier.clickable(
            onClickLabel =
                if (!hasItems) {
                    "リポジトリを開く"
                } else if (isOpen) {
                    "閉じる"
                } else {
                    "並べて見る"
                },
            role = Role.Button,
            onClick = { if (hasItems) onToggle() else uriHandler.openUri(place.url) },
        ),
    ) {
        Text(
            place.name,
            style = OctavoTheme.type.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (place.count != null) Text("${place.count}", style = OctavoTheme.type.body, color = colors.subtle)
        if (hasItems) {
            GlyphIcon(
                if (isOpen) Glyph.Up else Glyph.Down,
                null,
                size = 12.dp,
                tint = colors.subtle,
                strokeWidth = 2.6f,
            )
        }
    }
}

/** 1 つのリポジトリの中の、PR か Issue */
@Composable
private fun PlaceItems(place: ActivityPlace) =
    Column {
        val colors = OctavoTheme.colors
        val uriHandler = LocalUriHandler.current
        for (item in place.items) {
            ActivityRow(
                startIndent = 34.dp,
                Modifier.clickable(role = Role.Button) { uriHandler.openUri(item.url) },
            ) {
                val look = item.look(colors)
                GlyphIcon(look.glyph, look.label, size = 13.dp, tint = look.color, strokeWidth = 2.4f)
                Text(
                    item.title,
                    style = OctavoTheme.type.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("#${item.number}", style = OctavoTheme.type.meta, color = colors.subtle)
            }
        }
        if (place.rest > 0 && place.restUrl != null) {
            ActivityRow(
                startIndent = 34.dp,
                Modifier.clickable(role = Role.Button) { uriHandler.openUri(place.restUrl) },
            ) {
                GlyphIcon(Glyph.External, null, size = 13.dp, tint = colors.subtle)
                Text("ほか ${place.rest} 件をブラウザで見る", style = OctavoTheme.type.body, color = colors.subtle)
            }
        }
    }

@Composable
private fun ActivityRow(
    startIndent: Dp,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth().heightIn(min = 32.dp).padding(start = startIndent, end = 14.dp),
    content = content,
)

/** 年を選ばないときの範囲 */
private const val RECENT = "この 1 年"
