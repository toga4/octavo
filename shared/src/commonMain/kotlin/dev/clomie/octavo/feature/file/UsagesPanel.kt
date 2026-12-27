package dev.clomie.octavo.feature.file

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Spinner
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.Highlight
import dev.clomie.octavo.core.listing.ListHeading

/** 押した名前の、定義と参照元の一覧。右端のボタンのほか、「戻る」の操作でも閉じる */
@Composable
internal fun UsagesPanel(
    usages: Usages,
    onPerform: (FileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val close = { onPerform(FileAction.CloseUsages) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = close)
    Column(modifier.background(colors.background)) {
        HorizontalDivider(color = colors.line)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = ScreenEdge, end = 4.dp),
        ) {
            Text(
                usages.name,
                style = OctavoTheme.type.code(13.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (usages.isSearching) Spinner(description = "Searching")
            GlyphButton(Glyph.Close, "Close", close, glyphSize = 17.dp)
        }
        usages.error?.let { error ->
            ErrorRow(error, onRetry = { onPerform(FileAction.FindUsages(usages.name, usages.number)) })
        }
        LazyColumn(Modifier.weight(1f)) {
            usageItems("Definitions", usages.definitions, usages.name, onPerform)
            usageItems("References", usages.references, usages.name, onPerform)
            if (usages.isPartial) {
                item {
                    Text(
                        "Too many files use this name, so only some are shown",
                        style = OctavoTheme.type.meta,
                        color = colors.subtle,
                        modifier = Modifier.padding(horizontal = ScreenEdge, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private fun LazyListScope.usageItems(
    label: String,
    usages: List<Usage>,
    name: String,
    onPerform: (FileAction) -> Unit,
) {
    item { ListHeading(label, usages.size) }
    usages.groupBy { it.path }.forEach { (path, found) ->
        item {
            Row(Modifier.padding(start = ScreenEdge, end = ScreenEdge, top = 7.dp, bottom = 2.dp)) {
                PathText(path, OctavoTheme.type.meta)
            }
        }
        items(found) { usage -> UsageRow(usage, name, onClick = { onPerform(FileAction.OpenUsage(usage)) }) }
    }
}

@Composable
private fun UsageRow(
    usage: Usage,
    name: String,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val style = OctavoTheme.type.code(11.sp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = ScreenEdge, vertical = 7.dp),
    ) {
        Text(
            "${usage.number}",
            style = style,
            color = colors.subtle,
            textAlign = TextAlign.End,
            modifier = Modifier.width(30.dp),
        )
        Text(
            remember(usage, name, colors) { usage.toShownText(name, colors) },
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 字下げを除いた行 */
private fun Usage.toShownText(
    name: String,
    colors: OctavoColors,
): AnnotatedString {
    val text =
        line
            .toAnnotatedString(
                columns = null,
                colors.syntax,
                line.occurrences(name).map { Highlight(it, colors.nameBackground) },
            )
    return text.subSequence(text.indexOfFirst { it != ' ' }.coerceAtLeast(0), text.length)
}
