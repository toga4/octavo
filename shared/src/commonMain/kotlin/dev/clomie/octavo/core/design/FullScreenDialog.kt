package dev.clomie.octavo.core.design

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

/** 画像や図などを、今の画面に重ねて、全画面で見せる */
@Composable
internal fun FullScreenDialog(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = OctavoTheme.colors
    val scale = rememberWindowScale()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        scale.Content {
            Box(Modifier.fillMaxSize().background(colors.background)) {
                content()
                GlyphButton(
                    Glyph.Close,
                    "Close",
                    onClose,
                    Modifier.align(Alignment.TopEnd).safeDrawingPadding().background(colors.raised, CircleShape),
                )
            }
        }
    }
}
