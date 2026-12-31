package dev.clomie.octavo.feature.file

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/** 続いた行の上に置く、最後に変えたコミット。押すと、その差分を開く */
@Composable
internal fun BlameHeading(
    range: BlameRange,
    /** まだ読んでいなければ null */
    commit: BlamedCommit?,
    now: Instant,
    onOpenCommit: (sha: String) -> Unit,
    onOpenBefore: () -> Unit,
    modifier: Modifier = Modifier,
) = DisableSelection {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(BlameHeadingHeight)
                .background(colors.surface)
                .clickable(onClickLabel = "View commit") { onOpenCommit(range.sha) }
                .padding(start = ScreenEdge),
    ) {
        if (commit == null) {
            Text(range.sha.shortCommit(), style = type.metaCode, color = colors.subtle)
            return@Row
        }
        Avatar(commit.author, size = 15.dp)
        Text(
            commit.title,
            style = type.meta,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            commit.committedAt.toShortText(now, LocalDatePattern.current),
            style = type.meta,
            color = colors.subtle,
            maxLines = 1,
        )
        if (commit.parent == null) {
            Spacer(Modifier.width(BlameHeadingHeight))
        } else {
            GlyphButton(
                Glyph.Versions,
                "View blame prior to this change",
                onOpenBefore,
                size = BlameHeadingHeight,
                glyphSize = 14.dp,
                tint = colors.subtle,
            )
        }
    }
}

/** 上へ送って見えなくなった見出しを、画面の上の端に残す。次の見出しが来たら、押し上げられる */
@Composable
internal fun PinnedBlameHeading(
    blame: Blame,
    lines: LazyListState,
    modifier: Modifier = Modifier,
    content: @Composable (BlameRange) -> Unit,
) {
    val range by remember(blame, lines) {
        derivedStateOf {
            val top = lines.firstVisibleItemIndex + 1
            // 見出しが初めの位置にあるときは、重ねない
            val isInPlace = lines.firstVisibleItemScrollOffset == 0 && blame.startingAt(top) != null
            if (isInPlace) null else blame.at(top)
        }
    }
    range?.let {
        Row(
            modifier.graphicsLayer {
                val next =
                    lines.layoutInfo.visibleItemsInfo
                        .drop(1)
                        .firstOrNull { item -> blame.startingAt(item.index + 1) != null }
                translationY = minOf(0f, (next?.offset ?: Int.MAX_VALUE) - size.height)
            },
        ) { content(it) }
    }
}

/** 行の左の端に、変更の新しさを色で示す。新しいほど濃くする */
@Composable
internal fun Modifier.ageBar(range: BlameRange?): Modifier {
    if (range == null) return this
    val colors = OctavoTheme.colors
    val color = lerp(colors.line, colors.warning, (OLDEST - range.age) / (OLDEST - 1f))
    return drawWithContent {
        drawContent()
        drawRect(color, size = Size(3.dp.toPx(), size.height))
    }
}

private const val OLDEST = 10
private val BlameHeadingHeight = 30.dp
