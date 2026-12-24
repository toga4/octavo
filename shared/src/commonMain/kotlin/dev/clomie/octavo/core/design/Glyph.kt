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
    Back("M15 5l-7 7 7 7"),
    Check("M5 12.5l4.5 4.5L19 7.5"),
    Close("M6 6l12 12M18 6L6 18"),
    External("M13 5h6v6M19 5l-9 9M17 14v5H5V7h5"),
    Lock("M6 11h12v9H6zM8.5 11V7.5a3.5 3.5 0 0 1 7 0V11"),
    Merge(
        "M7 8.5v7M7 8.5a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M7 20a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5z" +
            "M17 14.5a2.25 2.25 0 1 0 0-4.5 2.25 2.25 0 0 0 0 4.5zM7 8.5c0 2.5 3 3.75 7.75 3.75",
    ),
    Person("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4.5 20.5a7.5 7.5 0 0 1 15 0"),
    Reload("M19 12a7 7 0 1 1-2-4.9M19 4v4.5h-4.5"),
    Running("M12 5a7 7 0 1 0 7 7"),
    Settings("M4 7h9M19 7h1M4 17h1M11 17h9M16 4.5v5M8 14.5v5"),
    Talk("M4 5h16v11H11l-4 4v-4H4z"),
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
