package dev.clomie.octavo.core.listing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelChips
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/** PR か Issue の行を並べる範囲。行に書くことを決める */
enum class ItemScope {
    /** 1 つのリポジトリ。リポジトリの名前を省く */
    Repository,

    /** 見ている人に関わるもの。リポジトリの持ち主と、ラベルを省く */
    Mine,

    /** GitHub の全体 */
    GitHub,
    ;

    /** 行に書く番号。[Mine] では、リポジトリの名前も付ける */
    internal fun labelOf(ref: ItemRef): String =
        when (this) {
            Repository, GitHub -> "#${ref.number}"
            Mine -> "${ref.repo} #${ref.number}"
        }

    /** 番号の前に書く、持ち主の付いたリポジトリの名前 */
    internal fun placeOf(ref: ItemRef): String? = if (this == GitHub) "${ref.owner}/${ref.repo}" else null
}

/** 一覧の 1 行。左端に状態のアイコンを、題名の下に、[label] (番号など)・[details]・時刻を並べ、その下に [labels] を続ける */
@Composable
fun ItemRow(
    look: StateLook,
    title: String,
    label: String,
    time: Instant,
    now: Instant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labels: List<Label> = emptyList(),
    /** [label] の前に書く場所。長ければ、ほかの項目に場所を空けて省く */
    place: String? = null,
    details: @Composable RowScope.() -> Unit,
) = ListRow(
    time,
    now,
    onClick,
    icon = { StateMark(look) },
    title = { Text(title, style = OctavoTheme.type.item) },
    modifier,
    footer = { if (labels.isNotEmpty()) LabelChips(labels, Modifier.padding(top = 5.dp, bottom = 1.dp)) },
) {
    if (place == null) SubtleText(label) else PlaceLabel(place, label, Modifier.weight(1f, fill = false))
    details()
}

/** 行の左端に置く、状態のアイコン。題名の 1 行目と中心をそろえる */
@Composable
fun StateMark(
    look: StateLook,
    modifier: Modifier = Modifier,
) = GlyphIcon(
    look.glyph,
    look.label,
    modifier.centerOnFirstLine(OctavoTheme.type.item, 15.dp),
    size = 15.dp,
    tint = look.color,
    strokeWidth = 2.4f,
)

@Composable
private fun PlaceLabel(
    place: String,
    label: String,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(4.dp)) {
    SubtleText(place, Modifier.weight(1f, fill = false))
    SubtleText(label)
}

/** 行の題名の下に並べる、短い文 */
@Composable
fun SubtleText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.meta,
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** 左端の [icon] と、[title]、その下の [details]・時刻、一番下の [footer] を並べる、一覧の行の枠 */
@Composable
fun ListRow(
    /** 分からないものでは null */
    time: Instant?,
    now: Instant,
    /** 開くものが無い行では null */
    onClick: (() -> Unit)?,
    icon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    footer: @Composable () -> Unit = {},
    /** 右端に置くボタン */
    end: (@Composable () -> Unit)? = null,
    details: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(9.dp),
    modifier =
        modifier
            .then(
                when {
                    onClick == null -> Modifier
                    onLongClick == null -> Modifier.clickable(onClick = onClick)
                    else -> Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)
                },
            ).fillMaxWidth()
            .padding(start = ScreenEdge, end = if (end == null) ScreenEdge else 2.dp),
) {
    Box(Modifier.padding(top = 8.dp)) { icon() }
    // 余白を行の全体に付けると、[end] の高さが足されて、文字の下だけが広く空く
    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
        title()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 9.dp),
                content = details,
            )
            if (time != null) {
                Text(
                    (now - time).toShortText(),
                    style = OctavoTheme.type.meta,
                    color = OctavoTheme.colors.subtle,
                    maxLines = 1,
                )
            }
        }
        footer()
    }
    if (end != null) Box(Modifier.align(Alignment.CenterVertically)) { end() }
}

/** 会話の数などの、アイコンと短い文字 */
@Composable
fun CountMark(
    glyph: Glyph,
    description: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        GlyphIcon(glyph, null, size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
        Text(
            text,
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** PR か Issue の作者 */
@Composable
fun AuthorMark(
    author: Actor,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Avatar(author, size = 15.dp)
        Text(author.name, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle, maxLines = 1)
    }
}
