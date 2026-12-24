package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.LineDisplay

/** 差分の右下に浮かせる操作 */
@Composable
internal fun Toolbar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        content = content,
        modifier =
            modifier
                .padding(insets)
                .padding(end = 8.dp + insets.calculateEndPadding(LayoutDirection.Ltr), bottom = 12.dp)
                .shadow(12.dp, CircleShape)
                .background(OctavoTheme.colors.raised, CircleShape)
                .padding(3.dp),
    )
}

@Composable
internal fun LineDisplayButton(
    lineDisplay: LineDisplay,
    onChange: (LineDisplay) -> Unit,
) {
    when (lineDisplay) {
        LineDisplay.Wrap -> {
            GlyphButton(Glyph.Wrap, "折り返して表示中", { onChange(LineDisplay.Scroll) }, glyphSize = 16.dp)
        }

        LineDisplay.Scroll -> {
            GlyphButton(Glyph.Scroll, "横に送って表示中", { onChange(LineDisplay.Wrap) }, glyphSize = 16.dp)
        }
    }
}
