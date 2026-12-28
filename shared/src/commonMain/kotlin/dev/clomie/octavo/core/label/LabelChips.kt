package dev.clomie.octavo.core.label

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.FactValue
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.pickFact

/** 題名の下に並べるラベル。[pick] が null なら変えられない。ラベルを押すと [onOpen] を呼び、行のほかの所では一覧を開く */
fun labelsFact(
    labels: List<Label>,
    pick: Pick<Label>?,
    onOpen: (Label) -> Unit,
): EditableFact =
    pickFact(
        Glyph.Tag,
        "Labels",
        hasLine = labels.isNotEmpty(),
        pick,
        item = { LabelChoice(it) },
        gap = 5.dp,
    ) { labels.forEach { LabelChip(it.name, it.color, Modifier.opensLabel(it, onOpen)) } }

@Composable
internal fun RowScope.LabelChoice(label: Label) =
    ChipChoice(label.name, label.color, label.description, Modifier.weight(1f))

/** 選ぶ一覧に置く、色の付いた名前と説明。色の無いものは、札にすると見えない余白が付くため、文で見せる */
@Composable
fun ChipChoice(
    name: String,
    color: LabelColor?,
    description: String?,
    modifier: Modifier = Modifier,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier,
) {
    if (color == null) FactValue(name) else LabelChip(name, color)
    Text(
        description.orEmpty(),
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
}

/** 一覧の行に並べるラベル。1 行に収まらない分は省く */
@Composable
fun LabelChips(
    labels: List<Label>,
    modifier: Modifier = Modifier,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    maxLines = 1,
    modifier = modifier,
) {
    labels.forEach { SmallLabelChip(it) }
}

/** 小さいラベル。一覧の行と、文の間に並べるときに使う */
@Composable
fun SmallLabelChip(
    label: Label,
    modifier: Modifier = Modifier,
) = SmallLabelChip(label.name, label.color, modifier)

/** ラベルと同じ大きさの、色の付いた名前 */
@Composable
fun SmallLabelChip(
    name: String,
    color: LabelColor?,
    modifier: Modifier = Modifier,
) = LabelChip(
    name,
    color,
    modifier,
    style = OctavoTheme.type.meta.copy(fontSize = 11.sp),
    horizontalPadding = 7.dp,
)

/** 押すと、[label] の付いた PR・Issue・Discussion の一覧を開く札にする */
fun Modifier.opensLabel(
    label: Label,
    onOpen: (Label) -> Unit,
): Modifier =
    clip(CircleShape).clickable(onClickLabel = "Find others with this label", role = Role.Button) { onOpen(label) }

/** 名前を [color] で塗った札。色が読めなかったものは、画面の配色の灰色で描く */
@Composable
fun LabelChip(
    name: String,
    color: LabelColor?,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.body.copy(fontSize = 12.sp),
    horizontalPadding: Dp = 9.dp,
) {
    val colors = OctavoTheme.colors
    val look = color?.style(colors.isDark) ?: LabelStyle(colors.raised, colors.text, Color.Transparent)
    Text(
        name,
        style = style,
        color = look.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(look.background, CircleShape)
                .border(1.dp, look.border, CircleShape)
                .padding(horizontal = horizontalPadding, vertical = 1.dp),
    )
}
