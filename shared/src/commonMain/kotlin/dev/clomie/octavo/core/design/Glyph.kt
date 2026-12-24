package dev.clomie.octavo.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 24 x 24 の枠に線で描くアイコン */
enum class Glyph(
    data: String,
) {
    Check("M5 12.5l4.5 4.5L19 7.5"),
    ;

    internal val path: Path by lazy { PathParser().parsePathString(data).toPath() }
}

/**
 * [glyph] を描く。
 *
 * [contentDescription] が null のアイコンは、読み上げの対象にしない。
 */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
    strokeWidth: Float = 2f,
) {
    val described =
        if (contentDescription == null) {
            modifier
        } else {
            modifier.semantics {
                this.contentDescription = contentDescription
                role = Role.Image
            }
        }
    Canvas(described.size(size)) {
        scale(this.size.width / VIEWPORT, pivot = Offset.Zero) {
            drawPath(
                path = glyph.path,
                color = tint,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private const val VIEWPORT = 24f
