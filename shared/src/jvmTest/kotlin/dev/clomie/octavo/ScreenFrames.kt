package dev.clomie.octavo

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File

/**
 * 操作の後、[millis] ミリ秒の時点ごとに画面を描き、`build/screens/<prefix>-<millis>.png` に書く。
 * 時刻は自動では進まないため、呼ぶ前に `mainClock.autoAdvance = false` にしておく。合否は判定しない。
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.saveFrames(
    prefix: String,
    vararg millis: Long,
) {
    var elapsed = 0L
    for (time in millis) {
        mainClock.advanceTimeBy(time - elapsed)
        elapsed = time
        val image = Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap())
        val png = checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { it.bytes }
        image.close()
        File("build/screens").apply { mkdirs() }.resolve("$prefix-$time.png").writeBytes(png)
    }
}
