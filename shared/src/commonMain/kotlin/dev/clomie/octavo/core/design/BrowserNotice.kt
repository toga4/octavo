package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 中身の代わりに見せる、アプリでは見られない理由と、ブラウザで開くボタン */
@Composable
fun BrowserNotice(
    reason: String,
    onOpenInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(reason, style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    GlyphButton(Glyph.External, "View in browser", onOpenInBrowser)
}
