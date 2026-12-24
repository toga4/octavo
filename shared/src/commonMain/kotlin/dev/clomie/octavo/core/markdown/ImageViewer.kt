package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.size.Size
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ZoomBox

/** 画像を全画面で見せる */
@Composable
internal fun ImageViewer(
    image: MarkdownImage,
    onClose: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            ZoomBox(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = rememberImageRequest(image.urlFor(colors.isDark), Size.ORIGINAL),
                    contentDescription = image.description,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            GlyphButton(
                Glyph.Close,
                "閉じる",
                onClose,
                Modifier.align(Alignment.TopEnd).safeDrawingPadding().background(colors.raised, CircleShape),
            )
        }
    }
}
