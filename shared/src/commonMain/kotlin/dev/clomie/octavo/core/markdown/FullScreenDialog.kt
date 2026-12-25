package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme

/** 画像や図を、全画面で見せる */
@Composable
internal fun FullScreenDialog(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = OctavoTheme.colors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            content()
            GlyphButton(
                Glyph.Close,
                "閉じる",
                onClose,
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().background(colors.raised, CircleShape),
            )
        }
    }
}
