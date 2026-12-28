package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MenuPanel
import dev.clomie.octavo.core.design.MenuRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 開いている文書の見出しの一覧を開き、選んだ見出しへ移る。見出しが無ければ、ボタンを出さない */
@Composable
fun OutlineButton(
    jump: HeadingJump,
    modifier: Modifier = Modifier,
) {
    val headings = jump.headings
    val top = headings.minOfOrNull { it.level } ?: return
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(Glyph.Bullets, "Outline", onClick = { isOpen = true }, glyphSize = 17.dp)
        MenuPanel(isOpen, onClose = { isOpen = false }, Modifier.widthIn(max = MaxWidth)) {
            headings.forEach { heading ->
                MenuRow(
                    Modifier.clickable(role = Role.Button) {
                        isOpen = false
                        jump.to(heading)
                    },
                    indent = Indent * (heading.level - top),
                ) {
                    Text(
                        heading.plainText(),
                        style = OctavoTheme.type.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 長い見出しがあっても、後ろの文書が見える幅 */
private val MaxWidth = 320.dp

/** 見出しが 1 つ深くなるごとの字下げ */
private val Indent = 14.dp
