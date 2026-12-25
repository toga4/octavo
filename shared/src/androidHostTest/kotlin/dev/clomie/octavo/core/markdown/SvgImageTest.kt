package dev.clomie.octavo.core.markdown

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import coil3.ImageLoader
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals

/** Android だけは、Skia ではなく別のライブラリで SVG を描く */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SvgImageTest {
    /** GitHub のバッジと同じく、viewBox が無い */
    @Test
    fun drawsWholeImageWithSize() = assertWhole("""width="40" height="20"""")

    @Test
    fun drawsWholeImageWithViewBox() = assertWhole("""viewBox="0 0 40 20"""")

    /** 左半分が赤、右半分が青の画像を、画面の細かさに合わせて 3 倍に広げて描き、右の端まで見えることを確かめる */
    private fun assertWhole(size: String) =
        runTest {
            val svg =
                """<svg xmlns="http://www.w3.org/2000/svg" $size>""" +
                    """<rect width="20" height="20" fill="#f00"/><rect x="20" width="20" height="20" fill="#00f"/></svg>"""
            val url = "data:image/svg+xml;base64," + Base64.encode(svg.encodeToByteArray())
            val context = RuntimeEnvironment.getApplication()

            val image = checkNotNull(ImageLoader(context).execute(imageRequest(context, url, InlineImage)).image)
            val screen = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
            Canvas(screen).run {
                scale(3f, 3f)
                image.draw(this)
            }

            assertEquals(listOf(40, 20), listOf(image.width, image.height))
            assertEquals(Color.RED, screen.getPixel(30, 30))
            assertEquals(Color.BLUE, screen.getPixel(70, 30))
            assertEquals(Color.BLUE, screen.getPixel(115, 55))
        }
}
