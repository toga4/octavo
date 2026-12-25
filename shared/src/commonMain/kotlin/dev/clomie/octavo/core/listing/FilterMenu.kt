package dev.clomie.octavo.core.listing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** organization とリポジトリを選んで、一覧を絞るボタン。[items] は、見ているタブの絞る前の一覧で、件数に使う */
@Composable
internal fun FilterButton(
    owners: List<FilterOwner>,
    filter: RepositoryFilter,
    items: List<ListedItem>,
    onChange: ((RepositoryFilter) -> RepositoryFilter) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        GlyphButton(
            Glyph.Filter,
            "organization とリポジトリで絞る",
            onClick = { isOpen = true },
            isFilled = filter.scopes.isNotEmpty(),
        )
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = OctavoTheme.colors.raised,
        ) {
            owners.forEachIndexed { index, owner ->
                if (index > 0) HorizontalDivider(color = OctavoTheme.colors.line)
                OwnerRows(owner, filter, items, onToggle = { scope -> onChange { it.toggle(scope, owner.repos) } })
            }
        }
    }
}

@Composable
private fun OwnerRows(
    owner: FilterOwner,
    filter: RepositoryFilter,
    items: List<ListedItem>,
    onToggle: (RepositoryScope) -> Unit,
) {
    val type = OctavoTheme.type
    val name = owner.actor.name
    val whole = RepositoryScope(name)
    val state =
        when {
            whole in filter.scopes -> ToggleableState.On
            filter.scopes.any { it.owner == name } -> ToggleableState.Indeterminate
            else -> ToggleableState.Off
        }

    fun count(scope: RepositoryScope) = items.count { scope.contains(it.ref) }

    ScopeRow(name, type.label.copy(fontSize = 13.sp), count(whole), state, indent = 0.dp, { onToggle(whole) }) {
        Avatar(owner.actor)
    }
    owner.repos.forEach { repo ->
        val scope = RepositoryScope(name, repo)
        ScopeRow(
            repo,
            type.body,
            count(scope),
            ToggleableState(filter.includes(scope)),
            indent = 27.dp,
            { onToggle(scope) },
        ) { GlyphIcon(Glyph.Repository, null, size = 15.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.2f) }
    }
}

@Composable
private fun ScopeRow(
    name: String,
    style: TextStyle,
    count: Int,
    state: ToggleableState,
    indent: Dp,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .width(264.dp)
                .triStateToggleable(state, role = Role.Checkbox, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(start = 12.dp + indent, end = 13.dp),
    ) {
        icon()
        Text(name, style = style, modifier = Modifier.weight(1f))
        Text("$count", style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
        CheckMark(state != ToggleableState.Off, isPartial = state == ToggleableState.Indeterminate)
    }
}

/** 選んだ organization とリポジトリ。押すと、1 つずつ外す */
@Composable
internal fun FilterChips(
    owners: List<FilterOwner>,
    filter: RepositoryFilter,
    onRemove: (RepositoryScope) -> Unit,
    modifier: Modifier = Modifier,
) {
    val actors = owners.associate { it.actor.name to it.actor }
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        filter.scopes.forEach { scope ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(OctavoTheme.colors.raised)
                        .clickable(onClickLabel = "絞り込みをやめる", role = Role.Button) { onRemove(scope) }
                        .heightIn(min = 30.dp)
                        .padding(start = 8.dp, end = 10.dp),
            ) {
                actors[scope.owner]?.let { Avatar(it, size = 16.dp) }
                ScopeName(scope)
                GlyphIcon(Glyph.Close, null, size = 12.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.6f)
            }
        }
    }
}

@Composable
private fun ScopeName(scope: RepositoryScope) {
    val owner = SpanStyle(color = OctavoTheme.colors.subtle, fontWeight = FontWeight.Normal)
    Text(
        buildAnnotatedString {
            if (scope.repo == null) {
                append(scope.owner)
            } else {
                withStyle(owner) { append("${scope.owner}/") }
                append(scope.repo)
            }
        },
        style = OctavoTheme.type.label,
    )
}
