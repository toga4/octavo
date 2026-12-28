package dev.clomie.octavo.feature.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.label.SmallLabelChip
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.listing.StateMark
import dev.clomie.octavo.core.time.toDateText
import dev.clomie.octavo.core.time.toShortDateText
import kotlin.time.Instant

/** Project の 1 件。[view] が見せる値を、題名の下に並べる */
@Composable
internal fun ProjectItemRow(
    item: ProjectItem,
    view: ProjectView?,
    now: Instant,
    onOpen: (ItemRef) -> Unit,
) {
    val look = item.content.look(OctavoTheme.colors)
    val ref = item.content.ref
    // 見出しと列の名前で分かる値は、行に繰り返さない
    val hidden = setOfNotNull(view?.groupBy?.id, view?.columnBy?.id)
    val values =
        view?.fields.orEmpty().filter { it.id !in hidden }.mapNotNull { field ->
            item.values[field.id]?.let { field to it }
        }
    ListRow(
        item.updatedAt,
        now,
        onClick = ref?.let { { onOpen(it) } },
        icon = { StateMark(look) },
        title = {
            val isHidden = item.content == ProjectItem.Content.Hidden
            val color = if (isHidden) OctavoTheme.colors.subtle else OctavoTheme.colors.text
            Text(item.content.title, style = OctavoTheme.type.item, color = color)
        },
        footer = {
            val chips = values.filter { it.second !is ProjectValue.People }
            if (chips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 5.dp, bottom = 1.dp),
                ) { chips.forEach { (field, value) -> ValueChips(field, value) } }
            }
        },
    ) {
        Text(
            ref?.let { "${it.owner}/${it.repo} #${it.number}" } ?: look.label,
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        values.map { it.second }.filterIsInstance<ProjectValue.People>().flatMap { it.people }.forEach {
            Avatar(it, size = 15.dp)
        }
    }
}

@Composable
private fun ValueChips(
    field: ProjectField,
    value: ProjectValue,
) = when (value) {
    is ProjectValue.Plain -> {
        PlainChips(field, value.value)
    }

    is ProjectValue.Iteration -> {
        NamedText(value.title, "${value.start.toShortDateText()} – ${value.end.toShortDateText()}")
    }

    is ProjectValue.Labels -> {
        value.labels.forEach { SmallLabelChip(it) }
    }

    is ProjectValue.Name -> {
        NamedText(field.name, value.name)
    }

    is ProjectValue.People -> {}
}

@Composable
private fun PlainChips(
    field: ProjectField,
    value: FieldValue,
) = when (value) {
    is FieldValue.Text -> NamedText(field.name, value.text)
    is FieldValue.Number -> NamedText(field.name, "$value")
    is FieldValue.Date -> NamedText(field.name, value.date.toDateText())
    is FieldValue.Selected -> value.options.forEach { SmallLabelChip(it.name, it.color) }
}

/** 数や日付だけでは何の値か分からないため、名前を添える */
@Composable
private fun NamedText(
    name: String,
    text: String,
) = Text(
    "$name $text",
    style = OctavoTheme.type.meta.copy(fontSize = 11.sp),
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

private val ProjectItem.Content.title: String
    get() =
        when (this) {
            is ProjectItem.Content.Issue -> issue.title
            is ProjectItem.Content.Pull -> pull.title
            is ProjectItem.Content.Draft -> title
            ProjectItem.Content.Hidden -> "You don't have access to this item"
        }

private val ProjectItem.Content.ref: ItemRef?
    get() =
        when (this) {
            is ProjectItem.Content.Issue -> issue.ref
            is ProjectItem.Content.Pull -> pull.ref
            is ProjectItem.Content.Draft, ProjectItem.Content.Hidden -> null
        }

private fun ProjectItem.Content.look(colors: OctavoColors): StateLook =
    when (this) {
        is ProjectItem.Content.Issue -> issue.status.look(colors)
        is ProjectItem.Content.Pull -> StateLook(pull.state.name, pull.state.glyph, pull.state.color(colors))
        is ProjectItem.Content.Draft -> StateLook("Draft", Glyph.DottedCircle, colors.subtle)
        ProjectItem.Content.Hidden -> StateLook("Hidden", Glyph.Lock, colors.subtle)
    }
