package dev.clomie.octavo.core.code

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView

/** 一覧の下に続ける README。[label] を押すと、そのファイルを開く */
@Composable
fun ReadmeSection(
    readme: Document,
    label: String,
    onOpen: () -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    /** 見出しの右の端に置く */
    button: @Composable () -> Unit = {},
) {
    Column(modifier) {
        ReadmeHeading(label, onOpen, button = button)
        ReadmeBody(readme, actions)
    }
}

/** README のファイルの名前。[button] を右の端に置く */
@Composable
fun ReadmeHeading(
    label: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    button: @Composable () -> Unit = {},
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClickLabel = "Open file", role = Role.Button, onClick = onOpen)
                        .heightIn(min = HeadingHeight)
                        .padding(horizontal = ScreenEdge),
            ) {
                GlyphIcon(Glyph.File, null, size = 13.dp, tint = colors.subtle)
                PathText(label, OctavoTheme.type.label)
            }
            // ボタンの有無で、下の文が動かないようにする
            Box(Modifier.height(HeadingHeight)) { button() }
        }
        HorizontalDivider(color = colors.line)
    }
}

@Composable
fun ReadmeBody(
    readme: Document,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) = MarkdownView(readme.blocks, actions, modifier.padding(horizontal = ScreenEdge, vertical = 12.dp))

private val HeadingHeight = 36.dp
