package dev.clomie.octavo.core.mention

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.change
import dev.clomie.octavo.core.editor.content
import kotlinx.coroutines.flow.filterNotNull

/**
 * 文を書く欄 [field] に、メンションの候補を重ねる。
 *
 * カーソルの前に書きかけの名前があると、[onFind] を呼び、[people] のうち名前の合う人を出す。
 */
@Composable
fun MentionBox(
    draft: TextFieldState,
    people: List<Person>,
    place: ListPlace,
    onFind: (String) -> Unit,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    val mention by remember(draft) { derivedStateOf { draft.content.mentionDraft() } }
    val currentOnFind by rememberUpdatedState(onFind)
    LaunchedEffect(draft) { snapshotFlow { mention?.word }.filterNotNull().collect { currentOnFind(it) } }
    Box(modifier) {
        field()
        val written = mention ?: return@Box
        val candidates = people.candidatesFor(written.word)
        if (candidates.isEmpty()) return@Box
        PeopleList(
            candidates,
            onSelect = { person -> draft.change { it.mention(written, person) } },
            Modifier
                .then(
                    when (place) {
                        ListPlace.Above -> Modifier.outside { listHeight -> -listHeight }
                        ListPlace.Inside -> Modifier.align(Alignment.BottomStart)
                        ListPlace.Below -> Modifier.align(Alignment.BottomStart).outside { 0 }
                    },
                ).padding(end = 10.dp),
        )
    }
}

/** メンションの候補を出す場所 */
enum class ListPlace {
    /** 欄の上。下にキーボードがある欄で使う */
    Above,

    /** 欄の中の、下の端。画面いっぱいに広げた欄で使う */
    Inside,

    /** 欄の下。画面の上のほうにある欄で使う */
    Below,
}

/** 自身の高さから [y] が決めた位置にずらして置く。親の大きさは変えない */
private fun Modifier.outside(y: (listHeight: Int) -> Int): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        layout(placeable.width, 0) { placeable.place(0, y(placeable.height)) }
    }

@Composable
private fun PeopleList(
    people: List<Person>,
    onSelect: (Person) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(12.dp, ListShape)
            .background(OctavoTheme.colors.raised, ListShape)
            .heightIn(max = 190.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
    ) {
        people.forEachIndexed { index, person ->
            // PR にかかわる人と、ほかの人を分ける
            if (person.role == null && index > 0 && people[index - 1].role != null) {
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
            PersonRow(person, onClick = { onSelect(person) })
        }
    }
}

@Composable
private fun PersonRow(
    person: Person,
    onClick: () -> Unit,
) {
    val subtle = OctavoTheme.colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                // 焦点を取ると、書いている途中でキーボードが閉じる
                .focusProperties { canFocus = false }
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 36.dp)
                .padding(horizontal = 12.dp),
    ) {
        Avatar(person.actor, size = 22.dp)
        Text(person.login, style = OctavoTheme.type.label, maxLines = 1)
        Text(
            person.name.orEmpty(),
            style = OctavoTheme.type.meta,
            color = subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        when (person.role) {
            Person.Role.PullAuthor -> {
                GlyphIcon(Glyph.Open, "Pull request author", size = 15.dp, tint = subtle)
            }

            Person.Role.IssueAuthor -> {
                GlyphIcon(Glyph.Issue, "Issue author", size = 15.dp, tint = subtle)
            }

            Person.Role.DiscussionAuthor -> {
                GlyphIcon(Glyph.Talk, "Discussion author", size = 15.dp, tint = subtle)
            }

            Person.Role.Reviewer -> {
                GlyphIcon(Glyph.Reviewer, "Reviewer", size = 15.dp, tint = subtle)
            }

            Person.Role.Assignee -> {
                GlyphIcon(Glyph.Person, "Assignee", size = 15.dp, tint = subtle)
            }

            Person.Role.Participant -> {
                GlyphIcon(Glyph.Talk, "Participant", size = 15.dp, tint = subtle)
            }

            null -> {}
        }
    }
}

private val ListShape = RoundedCornerShape(12.dp)
