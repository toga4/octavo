package dev.clomie.octavo.core.query

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.change
import dev.clomie.octavo.core.editor.content
import dev.clomie.octavo.core.label.LabelChip
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * 検索欄 [field] に書いている言葉に合う条件か、書いている条件の値を、横一列に並べる。
 *
 * 画面の一番下に置くと、キーボードのすぐ上に出る。値を GitHub から読む条件を書き始めると、[onFind] を呼ぶ。
 */
@Composable
fun QuerySuggestions(
    field: TextFieldState,
    scope: QueryScope,
    found: Map<RemoteValues, List<Suggestion>>,
    onFind: (RemoteValues, word: String) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()),
) {
    val draft by remember(field) { derivedStateOf { field.content.queryDraft() } }
    val currentOnFind by rememberUpdatedState(onFind)
    LaunchedEffect(field, scope) {
        snapshotFlow { draft?.let { it.qualifier?.takeIf(scope::accepts)?.remoteValues(scope) to it.word } }
            .collect { wanted -> wanted?.first?.let { currentOnFind(it, wanted.second) } }
    }
    val written = draft ?: return
    val suggestions = suggestionsFor(written, scope, found, today)
    if (suggestions.isEmpty()) return
    Column(modifier.fillMaxWidth().background(OctavoTheme.colors.surface)) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        // 並べるものが変わったら、左端から見せる
        key(written.qualifier, written.word) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = ScreenEdge, vertical = 6.dp),
            ) {
                suggestions.forEach { suggestion ->
                    SuggestionChip(suggestion, onClick = { field.change { it.fill(written, suggestion) } })
                }
            }
        }
    }
}

@Composable
private fun SuggestionChip(
    suggestion: Suggestion,
    onClick: () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        Modifier
            .clip(CircleShape)
            // ラベルは、それ自体が縁を持つ
            .then(if (suggestion.tag == null) Modifier.border(1.dp, OctavoTheme.colors.line, CircleShape) else Modifier)
            // 焦点を取ると、書いている途中でキーボードが閉じる
            .focusProperties { canFocus = false }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(horizontal = if (suggestion.tag == null) 11.dp else 0.dp),
) {
    suggestion.actor?.let { Avatar(it, size = 18.dp) }
    if (suggestion.tag == null) {
        Text(suggestion.label, style = OctavoTheme.type.label, maxLines = 1)
    } else {
        LabelChip(suggestion.tag.name, suggestion.tag.color)
    }
}

/** [words] に [scope] で使えない条件があれば伝える。GitHub は、使えない条件を無視するか、ただの言葉として探す */
@Composable
fun UnsupportedNotice(
    words: String,
    scope: QueryScope,
    modifier: Modifier = Modifier,
) {
    val rejected = scope.rejected(words)
    if (rejected.isEmpty()) return
    val place = if (rejected.any { scope.target !in it.targets }) "for ${scope.target.noun}" else "in one repository"
    Text(
        "Not supported $place: ${rejected.joinToString { "${it.key}:" }}",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.warning,
        modifier = modifier.padding(horizontal = ScreenEdge, vertical = 8.dp),
    )
}
