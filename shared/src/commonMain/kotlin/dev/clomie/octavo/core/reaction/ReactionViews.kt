package dev.clomie.octavo.core.reaction

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme

/** 付いているリアクションと数。押すと、自分のものを付け外しする。[button] を、その後ろに並べる */
@Composable
fun ReactionChips(
    reactions: Reactions,
    onSet: (ReactionKind, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    button: @Composable () -> Unit = {},
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        reactions.items.forEach { reaction ->
            ReactionChip(reaction, reactions.canReact, onChange = { onSet(reaction.kind, it) })
        }
        button()
    }
}

@Composable
private fun ReactionChip(
    reaction: Reaction,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(if (reaction.isMine) colors.keyword.copy(alpha = MINE_ALPHA) else Color.Transparent)
                .border(1.dp, if (reaction.isMine) colors.keyword else colors.line, CircleShape)
                .toggleable(reaction.isMine, enabled = enabled, onValueChange = onChange)
                .heightIn(min = 26.dp)
                .padding(horizontal = 9.dp),
    ) {
        Text(reaction.kind.emoji, fontSize = 12.5.sp)
        Text(
            "${reaction.count}",
            style = OctavoTheme.type.label.copy(fontSize = 11.5.sp),
            color = if (reaction.isMine) colors.keyword else colors.subtle,
        )
    }
}

/** 付けるリアクションを選ぶボタン */
@Composable
fun ReactionButton(
    reactions: Reactions,
    onSet: (ReactionKind, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!reactions.canReact) return
    var isOpen by remember(reactions.subjectId) { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(
            Glyph.Smile,
            "リアクションを付ける",
            onClick = { isOpen = true },
            size = 32.dp,
            glyphSize = 16.dp,
            tint = OctavoTheme.colors.subtle,
        )
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(27.dp),
            containerColor = OctavoTheme.colors.raised,
        ) {
            Row(Modifier.padding(horizontal = 8.dp)) {
                ReactionKind.entries.forEach { kind ->
                    val isMine = reactions.isMine(kind)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isMine) {
                                        OctavoTheme.colors.keyword.copy(alpha = MINE_ALPHA)
                                    } else {
                                        Color.Transparent
                                    },
                                ).toggleable(isMine) {
                                    isOpen = false
                                    onSet(kind, it)
                                }.size(38.dp),
                    ) { Text(kind.emoji, fontSize = 18.sp) }
                }
            }
        }
    }
}

private const val MINE_ALPHA = 0.16f
