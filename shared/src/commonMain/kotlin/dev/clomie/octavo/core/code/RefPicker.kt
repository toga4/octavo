package dev.clomie.octavo.core.code

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChip
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu

/** 見ている版を見せ、押すと、ブランチとタグの一覧から選び直せるボタン */
@Composable
fun RefPicker(
    revision: Revision,
    /** [revision] が、リポジトリの既定のブランチである */
    isDefault: Boolean,
    refs: Choices<RefChoice>,
    onFind: (String) -> Unit,
    onSelect: (RefChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        MenuChip(
            revision.label,
            "Switch branches or tags",
            onClick = { isOpen = true },
            isChosen = !isDefault,
            glyph = revision.glyph,
        )
        PickMenu(
            isOpen,
            Pick(
                picked = if (revision.isCommit) emptyList() else listOf(RefChoice(revision.name, revision.isTag)),
                choices = refs,
                onFind = onFind,
                onPick = {
                    isOpen = false
                    onSelect(it)
                },
            ),
            hint = "Find a branch or tag",
            width = 288.dp,
            onClose = { isOpen = false },
        ) {
            RefLabel(it, Modifier.weight(1f))
        }
    }
}

/** 版を選ぶ一覧に置く、ブランチかタグの名前 */
@Composable
fun RefLabel(
    ref: RefChoice,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    GlyphIcon(if (ref.isTag) Glyph.Tag else Glyph.Branch, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
    Text(ref.name, style = OctavoTheme.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
