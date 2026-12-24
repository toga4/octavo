package dev.clomie.octavo.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** 八つ折りの紙の 1 枚だけに印を付けたロゴ */
@Composable
fun Logo(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Canvas(modifier.size(size).semantics { contentDescription = "Octavo" }) {
        scale(this.size.width / VIEWPORT, pivot = Offset.Zero) {
            drawPath(Leaves, colors.text)
            drawPath(MarkedLeaf, colors.mark)
        }
    }
}

private const val VIEWPORT = 48f

private val Leaves =
    PathParser()
        .parsePathString(
            "M4 6h9v17H4zM14.4 6h9v17h-9zM24.8 6h9v17h-9z" +
                "M4 25h9v17H4zM14.4 25h9v17h-9zM24.8 25h9v17h-9zM35.2 25h9v17h-9z",
        ).toPath()

private val MarkedLeaf = PathParser().parsePathString("M35.2 6h9v12l-5 5h-4z").toPath()
