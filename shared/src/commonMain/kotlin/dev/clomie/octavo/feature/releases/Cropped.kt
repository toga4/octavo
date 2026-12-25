package dev.clomie.octavo.feature.releases

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** [content] を [maxHeight] まで見せる。続きがあれば、下の端を [fade] の色で薄くする */
@Composable
internal fun Cropped(
    maxHeight: Dp,
    fade: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var hasRest by remember { mutableStateOf(false) }
    val drawFade =
        Modifier.drawWithContent {
            drawContent()
            if (hasRest) {
                val start = size.height - FadeHeight.toPx()
                drawRect(Brush.verticalGradient(listOf(fade.copy(alpha = 0f), fade), startY = start))
            }
        }
    Layout(content, modifier.clipToBounds().then(drawFade)) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val shown = height.coerceAtMost(maxHeight.roundToPx())
        hasRest = shown < height
        layout(placeables.maxOfOrNull { it.width } ?: 0, shown) { placeables.forEach { it.place(0, 0) } }
    }
}

private val FadeHeight = 48.dp
