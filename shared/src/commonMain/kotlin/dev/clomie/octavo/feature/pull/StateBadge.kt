package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.badgeColor
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullState

/** GitHub と同じ表記の状態。押すと、変えられる先を選べる */
@Composable
internal fun StateBadge(
    pull: Pull,
    isChanging: Boolean,
    onPerform: (PullAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val actions = if (pull.canChangeState) pull.state.actions else emptyList()
    var isOpen by remember { mutableStateOf(false) }
    val content = if (pull.state == PullState.Draft) colors.text else colors.background
    Box {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clip(CircleShape)
                    .background(pull.state.badgeColor(colors))
                    .clickable(
                        enabled = actions.isNotEmpty() && !isChanging,
                        onClickLabel = "状態を変える",
                        role = Role.DropdownList,
                    ) { isOpen = true }
                    .heightIn(min = 30.dp)
                    .padding(start = 10.dp, end = if (actions.isEmpty()) 12.dp else 8.dp),
        ) {
            GlyphIcon(pull.state.glyph, null, size = 14.dp, tint = content, strokeWidth = 2.4f)
            Text(pull.state.name, style = OctavoTheme.type.label, color = content)
            if (actions.isNotEmpty()) {
                GlyphIcon(
                    if (isChanging) Glyph.Running else Glyph.Down,
                    contentDescription = null,
                    size = 12.dp,
                    tint = content,
                    strokeWidth = 3f,
                )
            }
        }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colors.raised,
        ) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label, style = OctavoTheme.type.label.copy(fontSize = 13.sp)) },
                    leadingIcon = { GlyphIcon(action.glyph, null, tint = action.color(colors), strokeWidth = 2.2f) },
                    onClick = {
                        isOpen = false
                        onPerform(action)
                    },
                )
            }
        }
    }
}

internal val PullAction.label: String
    get() =
        when (this) {
            PullAction.Ready -> "Ready"
            PullAction.ConvertToDraft -> "Convert to draft"
            PullAction.Close -> "Close"
            PullAction.Reopen -> "Reopen"
        }

/** 操作の後の PR の状態。操作のアイコンと色は、その状態と同じにする */
private val PullAction.resultState: PullState
    get() =
        when (this) {
            PullAction.Ready, PullAction.Reopen -> PullState.Open
            PullAction.ConvertToDraft -> PullState.Draft
            PullAction.Close -> PullState.Closed
        }

internal val PullAction.glyph: Glyph get() = resultState.glyph

private fun PullAction.color(colors: OctavoColors): Color = resultState.color(colors)
