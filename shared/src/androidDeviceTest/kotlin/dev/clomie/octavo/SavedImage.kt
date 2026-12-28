package dev.clomie.octavo

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.assertTrue

/** 今の画面を写す */
internal fun takeScreen(): Bitmap =
    InstrumentationRegistry
        .getInstrumentation()
        .uiAutomation
        .takeScreenshot()
        .copy(Bitmap.Config.ARGB_8888, false)

/** 人が見て確かめるために、画像を [name] の名前で残す。`smoke.sh` が、CI の成果物に入れる */
internal fun Bitmap.saveAs(name: String) {
    val file =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext.filesDir
            .resolve(name)
    assertTrue(file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) })
}
