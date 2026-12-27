package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.text.toShortCount

/** 押すと一覧を絞り込み、もう一度押すと戻すボタン。選んでいる見た目は [MenuChip] と同じにする */
@Composable
fun ToggleChip(
    label: String,
    /** まだ数えていなければ null */
    count: Int?,
    isOn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Glyph? = null,
    glyphTint: Color = OctavoTheme.colors.subtle,
    isGlyphFilled: Boolean = false,
) {
    val colors = OctavoTheme.colors
    val shape =
        if (isOn) Modifier.background(colors.raised) else Modifier.border(1.dp, colors.line, CircleShape)
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clip(CircleShape)
                .then(shape)
                .toggleable(isOn, role = Role.Switch) { onToggle() }
                .heightIn(min = 30.dp)
                .padding(horizontal = 11.dp),
    ) {
        glyph?.let {
            GlyphIcon(it, null, size = 13.dp, tint = glyphTint, strokeWidth = 2.4f, isFilled = isGlyphFilled)
        }
        Text(
            buildAnnotatedString {
                append(label)
                if (count != null) withStyle(SpanStyle(color = colors.subtle)) { append(" ${count.toShortCount()}") }
            },
            style = OctavoTheme.type.label,
            color = if (isOn) colors.text else colors.subtle,
            maxLines = 1,
        )
    }
}
