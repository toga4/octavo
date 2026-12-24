package dev.clomie.octavo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import dev.clomie.octavo.core.design.OctavoTheme
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.lang.reflect.InvocationTargetException
import javax.swing.SwingUtilities

/**
 * スマートフォンの大きさ (412 x 915 dp) で画面を描き、`build/screens/<name>.png` に書く。
 *
 * デザインと見比べるための画像で、合否は判定しない。
 */
fun renderScreen(
    name: String,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) = stage(darkTheme, content) {
    // 効果とアニメーションが落ち着くまで、時刻を進めて描き直す
    advance(SETTLE_MILLIS)
    save(name)
}

/**
 * 時刻を自分で進めながら画面を描く場。画面の遷移の途中を描くときに使う。
 *
 * 画像はヒープの外のメモリを使い、GC が動くまで残るため、使い終えたらすぐに解放する。
 * 画面の遷移は、Android のメインスレッドと同じく、Swing のイベントスレッドでだけ状態を変えられるため、[block] はそのスレッドで動く。
 */
class Stage internal constructor(
    private val scene: ImageComposeScene,
) {
    private var millis = 0L

    /** 時刻を [duration] ミリ秒進める。途中のコマも描き、アニメーションを進める */
    fun advance(duration: Long) {
        val end = millis + duration
        while (millis < end) {
            millis = minOf(millis + FRAME_MILLIS, end)
            scene.render(millis * NANOS_PER_MILLI).close()
        }
    }

    /** 今の画面を描いて [block] に渡す。画像は、[block] を終えるときに解放する */
    fun <R> frame(block: (Image) -> R): R = scene.render(millis * NANOS_PER_MILLI).use(block)

    /** 画面の [x] と [y] (幅と高さに対する割合) にある点の色 (ARGB) */
    fun colorAt(
        x: Float,
        y: Float,
    ): Int =
        frame { image ->
            Bitmap.makeFromImage(image).use { it.getColor((x * image.width).toInt(), (y * image.height).toInt()) }
        }

    /** 画面の高さの [y] (割合) にある横一列の色 (ARGB)。左から右へ並ぶ */
    fun row(y: Float): List<Int> =
        frame { image ->
            Bitmap.makeFromImage(image).use { bitmap ->
                List(image.width) { bitmap.getColor(it, (y * image.height).toInt()) }
            }
        }

    /** 画面の [fromX] から [toX] (幅に対する割合) まで、高さ [y] (高さに対する割合) で、指を離さずに引く */
    fun drag(
        fromX: Float,
        toX: Float,
        y: Float,
    ) {
        fun at(x: Float) = Offset(x * WIDTH * SCALE, y * HEIGHT * SCALE)
        scene.sendPointerEvent(PointerEventType.Press, at(fromX), type = PointerType.Touch)
        for (step in 1..DRAG_STEPS) {
            advance(FRAME_MILLIS)
            scene.sendPointerEvent(
                PointerEventType.Move,
                at(fromX + (toX - fromX) * step / DRAG_STEPS),
                type = PointerType.Touch,
            )
        }
        advance(FRAME_MILLIS)
    }

    fun save(name: String) {
        val png = frame { image -> checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { it.bytes } }
        File("build/screens").apply { mkdirs() }.resolve("$name.png").writeBytes(png)
    }
}

fun stage(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
    block: Stage.() -> Unit,
) = onMainThread {
    ImageComposeScene(width = WIDTH * SCALE, height = HEIGHT * SCALE, density = Density(SCALE.toFloat())) {
        OctavoTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background)) { content() }
        }
    }.use { Stage(it).block() }
}

private fun onMainThread(block: () -> Unit) {
    try {
        SwingUtilities.invokeAndWait(block)
    } catch (e: InvocationTargetException) {
        throw e.targetException
    }
}

private const val WIDTH = 412
private const val HEIGHT = 915
private const val SCALE = 2
private const val DRAG_STEPS = 10
private const val SETTLE_MILLIS = 960L
private const val FRAME_MILLIS = 16L
private const val NANOS_PER_MILLI = 1_000_000L
