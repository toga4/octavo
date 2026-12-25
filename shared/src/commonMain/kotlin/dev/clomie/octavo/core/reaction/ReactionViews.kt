package dev.clomie.octavo.core.reaction

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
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
import dev.clomie.octavo.core.design.Text

/** 付いているリアクションと数、付けるリアクションを選ぶボタン。並んでいるものを押すと、自分のものを付け外しする */
@Composable
fun ReactionRow(
    reactions: Reactions,
    onSet: (ReactionKind, Boolean) -> Unit,
    modifier: Modifier = Modifier,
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
        if (reactions.canReact) {
            // 押せる範囲を広げたまま、行の高さを抑える。並ぶものが無ければ、顔の印を本文の左端にそろえる
            val start = if (reactions.items.isEmpty()) (GlyphSize - ButtonSize) / 2 else 0.dp
            ReactionButton(
                reactions,
                onSet,
                Modifier.height(ChipHeight).wrapContentHeight(unbounded = true).offset(x = start),
            )
        }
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
                .heightIn(min = ChipHeight)
                .padding(horizontal = 9.dp),
    ) {
        Text(reaction.kind.emoji, style = OctavoTheme.type.body.copy(fontSize = 12.5.sp))
        Text(
            "${reaction.count}",
            style = OctavoTheme.type.label.copy(fontSize = 11.5.sp),
            color = if (reaction.isMine) colors.keyword else colors.subtle,
        )
    }
}

/** 付けるリアクションを選ぶボタン */
@Composable
private fun ReactionButton(
    reactions: Reactions,
    onSet: (ReactionKind, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember(reactions.subjectId) { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(
            Glyph.Smile,
            "リアクションを付ける",
            onClick = { isOpen = true },
            size = ButtonSize,
            glyphSize = GlyphSize,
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
                    ) { Text(kind.emoji, style = OctavoTheme.type.body.copy(fontSize = 18.sp, lineHeight = 24.sp)) }
                }
            }
        }
    }
}

private const val MINE_ALPHA = 0.16f
private val ChipHeight = 26.dp
private val ButtonSize = 32.dp
private val GlyphSize = 16.dp
