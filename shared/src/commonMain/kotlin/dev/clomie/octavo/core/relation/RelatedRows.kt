package dev.clomie.octavo.core.relation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickState
import dev.clomie.octavo.core.reference.shortNameFrom

@Composable
fun IssueStatusIcon(
    status: IssueStatus,
    modifier: Modifier = Modifier,
) {
    val look = status.look(OctavoTheme.colors)
    GlyphIcon(look.glyph, look.label, modifier, size = 15.dp, tint = look.color, strokeWidth = 2.2f)
}

@Composable
fun PullStateIcon(
    state: PullState,
    description: String,
    modifier: Modifier = Modifier,
) = GlyphIcon(state.glyph, description, modifier, tint = state.color(OctavoTheme.colors), strokeWidth = 2.2f)

/** 選ぶ一覧に置く Issue。[current] と違うリポジトリなら、その名前も見せる */
@Composable
fun IssueChoice(
    issue: RelatedIssue,
    current: ItemRef,
    modifier: Modifier = Modifier,
) = ItemChoice(issue.title, issue.ref, current, modifier) { IssueStatusIcon(issue.status) }

/** 選ぶ一覧に置く PR。[current] と違うリポジトリなら、その名前も見せる */
@Composable
fun PullChoice(
    pull: RelatedPull,
    current: ItemRef,
    modifier: Modifier = Modifier,
) = ItemChoice(pull.title, pull.ref, current, modifier) { PullStateIcon(pull.state, pull.state.name) }

@Composable
private fun ItemChoice(
    title: String,
    ref: ItemRef,
    current: ItemRef,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier,
) {
    icon()
    Text(
        title,
        style = OctavoTheme.type.body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    Text(ref.shortNameFrom(current), style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
}

/** つなぐ Issue か PR を選ぶ一覧。[isFixed] が true のものは、つながりを外せない */
fun <T : Choice> relationPick(
    linked: List<T>,
    choices: Choices<T>,
    onFind: (word: String) -> Unit,
    onSet: (item: T, isOn: Boolean) -> Unit,
    isSingle: Boolean = false,
    isFixed: (T) -> Boolean = { false },
): Pick<T> {
    val fixed = linked.filter(isFixed).map { it.key }.toSet()
    return Pick(
        picked = linked,
        choices = choices,
        onFind = onFind,
        onPick = { item -> onSet(item, linked.none { it.key == item.key }) },
        isSingle = isSingle,
        stateOf = { item ->
            when {
                item.key in fixed -> PickState.Fixed
                linked.any { it.key == item.key } -> PickState.Picked
                else -> PickState.None
            }
        },
    )
}

/** 同じ関係の行。多いと本文が下へ押し出されるため、初めの数件だけを並べ、残りは押すと開く */
@Composable
fun <T> RelatedLines(
    items: List<T>,
    modifier: Modifier = Modifier,
    line: @Composable (T) -> Unit,
) = Column(modifier) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // 残りが 1 件なら、「1 more」の行と同じ高さで並べられる
    val shown = if (isOpen || items.size <= MAX_LINES + 1) items else items.take(MAX_LINES)
    shown.forEach { line(it) }
    if (shown.size < items.size) MoreLine(items.size - shown.size, onClick = { isOpen = true })
}

/** 省いた [count] 件を開く行 */
@Composable
fun MoreLine(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 35.dp)
                // アイコンの右の、題名の左端にそろえる
                .padding(start = 27.dp),
    ) {
        Text(
            "$count more",
            style = OctavoTheme.type.body,
            color = OctavoTheme.colors.subtle,
        )
    }
}

const val FIND_ITEM_HINT = "Find by title or number"
private const val MAX_LINES = 3
