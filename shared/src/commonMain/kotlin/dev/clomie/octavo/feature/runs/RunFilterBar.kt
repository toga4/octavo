package dev.clomie.octavo.feature.runs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.ListBarScope
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.listing.ChoiceLabel
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.PickFilter
import dev.clomie.octavo.core.pick.PersonLabel

/** 絞り込みの条件を選ぶボタンを、横に並べる */
@Composable
internal fun ListBarScope.RunFilterBar(
    state: RunsUiState,
    onPerform: (RunsAction) -> Unit,
) {
    val filter = state.filter

    fun change(next: RunFilter) = onPerform(RunsAction.Filter(next))
    FilterBar {
        PickFilter(
            filter.workflow,
            state.workflows,
            name = "Workflow",
            label = { it.name },
            onFind = { onPerform(RunsAction.FindWorkflows(it)) },
            onChange = { change(filter.copy(workflow = it)) },
        ) {
            val subtle = OctavoTheme.colors.subtle
            ChoiceLabel(it.name, color = if (it.isActive) Color.Unspecified else subtle)
            if (!it.isActive) GlyphIcon(Glyph.SlashedCircle, "Disabled", size = 14.dp, tint = subtle)
        }
        MenuFilter(
            filter.state,
            default = null,
            listOf(MenuChoice<RunState?>(null, "All")) +
                RunState.entries.map { value ->
                    val look = value.look(OctavoTheme.colors)
                    MenuChoice<RunState?>(value, look.label, startsGroup = value.ordinal == 0) {
                        GlyphIcon(look.glyph, null, tint = look.color, strokeWidth = 2.6f)
                    }
                },
            name = "Status",
            onChange = { change(filter.copy(state = it)) },
        )
        PickFilter(
            filter.branch,
            state.branches,
            name = "Branch",
            label = { it.name },
            onFind = { onPerform(RunsAction.FindBranches(it)) },
            onChange = { change(filter.copy(branch = it)) },
        ) { ChoiceLabel(it.name) }
        MenuFilter(
            filter.event,
            default = null,
            listOf(MenuChoice<RunEvent?>(null, "All")) +
                RunEvent.entries.map { MenuChoice<RunEvent?>(it, it.label, startsGroup = it.ordinal == 0) },
            name = "Event",
            onChange = { change(filter.copy(event = it)) },
        )
        PickFilter(
            filter.actor,
            state.actors,
            name = "Actor",
            label = { it.actor.name },
            onFind = { onPerform(RunsAction.FindActors(it)) },
            onChange = { change(filter.copy(actor = it)) },
        ) {
            Avatar(it.actor)
            PersonLabel(it.actor, it.name, Modifier.weight(1f))
        }
    }
}
