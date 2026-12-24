package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import dev.clomie.octavo.core.design.OctavoTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * スマートフォンの大きさ (412 x 915 dp) で画面を描き、`build/screens/<name>.png` に書く。
 *
 * デザインと見比べるための画像で、合否は判定しない。
 */
fun renderScreen(
    name: String,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    ImageComposeScene(width = 412 * SCALE, height = 915 * SCALE, density = Density(SCALE.toFloat())) {
        OctavoTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { content() }
        }
    }.use { scene ->
        // 効果とアニメーションが落ち着くまで、時刻を進めて描き直す。
        // 画像はヒープの外のメモリを使い、GC が動くまで残るため、使い終えたらすぐに解放する
        repeat(FRAMES) { scene.render(it * FRAME_NANOS).close() }
        val png =
            scene.render(FRAMES * FRAME_NANOS).use { image ->
                checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { it.bytes }
            }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
    }
}

private const val SCALE = 2
private const val FRAMES = 60
private const val FRAME_NANOS = 16_000_000L
