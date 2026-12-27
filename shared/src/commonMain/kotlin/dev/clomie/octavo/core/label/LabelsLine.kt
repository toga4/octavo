package dev.clomie.octavo.core.label

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.FactLabel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickLine

/** ラベルを並べた行。[pick] があれば、右端のボタンから選べる */
@Composable
fun LabelsLine(
    labels: List<Label>,
    pick: Pick<Label>?,
    modifier: Modifier = Modifier,
) {
    PickLine(pick, label = "Choose labels", hint = "Find by name", item = { LabelChoice(it) }, modifier) { button ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 35.dp),
        ) {
            FactLabel(Glyph.Tag, "Labels", showsName = labels.isEmpty())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
            ) {
                labels.forEach { LabelChip(it) }
            }
            button()
        }
    }
}

/** ラベルを選ぶ一覧。[onFind] は、候補を読むときに呼ぶ */
fun labelPick(
    labels: List<Label>,
    choices: Choices<Label>,
    onFind: () -> Unit,
    onSet: (Label, Boolean) -> Unit,
): Pick<Label> =
    Pick(
        picked = labels,
        choices = choices,
        onFind = { onFind() },
        onPick = { label -> onSet(label, labels.none { it.id == label.id }) },
    )

@Composable
internal fun RowScope.LabelChoice(label: Label) {
    LabelChip(label)
    Text(
        label.description.orEmpty(),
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
fun SmallLabelChip(label: Label) =
    LabelChip(label, OctavoTheme.type.meta.copy(fontSize = 11.sp), horizontalPadding = 7.dp)

/** リポジトリで設定した色で描く。色が読めなかったラベルは、画面の配色の灰色で描く */
@Composable
private fun LabelChip(
    label: Label,
    style: TextStyle = OctavoTheme.type.body.copy(fontSize = 12.sp),
    horizontalPadding: Dp = 9.dp,
) {
    val colors = OctavoTheme.colors
    val look = label.color?.style(colors.isDark) ?: LabelStyle(colors.raised, colors.text, Color.Transparent)
    Text(
        label.name,
        style = style,
        color = look.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .background(look.background, CircleShape)
                .border(1.dp, look.border, CircleShape)
                .padding(horizontal = horizontalPadding, vertical = 1.dp),
    )
}
