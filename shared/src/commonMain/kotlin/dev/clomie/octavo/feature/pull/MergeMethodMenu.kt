package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MenuChoice

/** マージの方法を選び直す「∨」 */
@Composable
internal fun MergeMethodMenu(
    methods: List<MergeMethod>,
    selected: MergeMethod?,
    onSelect: (MergeMethod) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(
            Glyph.Down,
            "マージの方法を選ぶ",
            onClick = { isOpen = true },
            size = 42.dp,
            glyphSize = 14.dp,
            tint = tint,
            strokeWidth = 3f,
        )
        ChoiceMenu(
            isOpen,
            methods.map { MenuChoice(it, it.title, isCurrent = it == selected) },
            onClose = { isOpen = false },
            onSelect = onSelect,
        )
    }
}

private val MergeMethod.title: String
    get() =
        when (this) {
            MergeMethod.Merge -> "merge commit"
            MergeMethod.Squash -> "squash"
            MergeMethod.Rebase -> "rebase"
        }

/** 「main へ」などの後に続ける言葉。履歴の残り方が変わるため、マージコミットを作らない方法は、名前を見せる */
internal val MergeMethod?.label: String
    get() =
        when (this) {
            null, MergeMethod.Merge -> "マージ"
            MergeMethod.Squash -> " squash マージ"
            MergeMethod.Rebase -> " rebase マージ"
        }
