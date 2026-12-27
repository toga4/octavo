package dev.clomie.octavo.core.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text

/**
 * コメントと CI の失敗を、まとめてコピーするボタン。
 *
 * [optional] があれば、一緒にコピーするかを選ぶ印を左に出す。忘れないように、初めは一緒にコピーする。
 */
@Composable
fun HandBar(
    handoff: Handoff,
    optional: Handoff.Part,
    onHand: (Handoff) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    var isIncluded by rememberSaveable { mutableStateOf(true) }
    val chosen = if (isIncluded) handoff else handoff.without(optional)
    // コピーするものが変わったら、コピーした印を消す
    var isCopied by rememberSaveable(chosen.noteIds, chosen.failures) { mutableStateOf(false) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = ScreenEdge, vertical = 8.dp),
    ) {
        val optionalCount = handoff.countOf(optional)
        if (optionalCount > 0) PartToggle(optional, optionalCount, isIncluded, onChange = { isIncluded = it })
        PillButton(
            onClick = {
                onHand(chosen)
                isCopied = true
            },
            enabled = chosen.count > 0,
            color = colors.mark,
            contentColor = colors.onMark,
            modifier = Modifier.weight(1f),
        ) {
            GlyphIcon(
                if (isCopied) Glyph.Check else Glyph.Copy,
                if (isCopied) "Copied" else null,
                size = 17.dp,
                strokeWidth = 2.2f,
            )
            Text(if (chosen.count > 0) "Copy ${chosen.count}" else "Copy")
        }
    }
}

/** [part] も一緒にコピーするかを切り替える */
@Composable
private fun PartToggle(
    part: Handoff.Part,
    count: Int,
    isIncluded: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val colors = OctavoTheme.colors
    val content = if (isIncluded) colors.text else colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(if (isIncluded) colors.markBackground else Color.Transparent)
                .border(1.5.dp, if (isIncluded) colors.mark else colors.line, CircleShape)
                .toggleable(isIncluded, role = Role.Checkbox, onValueChange = onChange)
                .heightIn(min = 42.dp)
                .padding(horizontal = 14.dp),
    ) {
        when (part) {
            Handoff.Part.Notes -> {
                GlyphIcon(Glyph.Talk, "Include comments", size = 15.dp, tint = content, strokeWidth = 2.6f)
            }

            Handoff.Part.Failures -> {
                GlyphIcon(Glyph.Close, "Include failed checks", size = 15.dp, tint = colors.removed, strokeWidth = 2.6f)
            }
        }
        Text("$count", style = OctavoTheme.type.label.copy(fontSize = 13.5.sp), color = content)
    }
}
