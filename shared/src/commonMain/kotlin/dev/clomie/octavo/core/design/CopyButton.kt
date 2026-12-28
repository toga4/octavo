package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** [source] をコピーする。コピーした後は、済んだことを印で示す */
@Composable
fun CopyButton(
    source: String,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    name: String = "Copy code",
) {
    val colors = OctavoTheme.colors
    var isCopied by remember(source) { mutableStateOf(false) }
    GlyphButton(
        if (isCopied) Glyph.Check else Glyph.Copy,
        if (isCopied) "Copied" else name,
        onClick = {
            onCopy(source)
            isCopied = true
        },
        modifier = modifier,
        size = 34.dp,
        glyphSize = 14.dp,
        tint = if (isCopied) colors.text else colors.subtle,
    )
}
